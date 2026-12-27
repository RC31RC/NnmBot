package com.nnm.bot.core.plugin.response;

import com.nnm.bot.common.error.SystemException;
import com.nnm.bot.core.channel.constant.BotChannelCapability;
import com.nnm.bot.core.config.ReplyProperties;
import com.nnm.bot.core.messaging.constant.BotMessageConstants.PartKind;
import com.nnm.bot.core.messaging.constant.BotMessageConstants;
import com.nnm.bot.core.messaging.model.BotMessageContext;
import com.nnm.bot.core.messaging.model.BotMessagePart;
import com.nnm.bot.core.messaging.sender.BotMessageSenderRouter;
import com.nnm.bot.core.plugin.api.CommandExecutionConfigurationDTO;
import com.nnm.bot.core.plugin.api.CommandResult;
import com.nnm.bot.core.plugin.api.PresentationPolicy;
import com.nnm.bot.core.plugin.api.ReplyAction;
import com.nnm.bot.core.plugin.api.ReplyBlock.File;
import com.nnm.bot.core.plugin.api.ReplyBlock.Image;
import com.nnm.bot.core.plugin.api.ReplyBlock.Markdown;
import com.nnm.bot.core.plugin.api.ReplyBlock.Text;
import com.nnm.bot.core.plugin.api.ReplyBlock;
import com.nnm.bot.core.plugin.api.ReplyMessage;
import com.nnm.bot.core.plugin.constant.CommandDeliveryConstants.Presentation;
import com.nnm.bot.core.plugin.constant.CommandExecutionConstants.CommandErrorCode;
import com.nnm.bot.core.plugin.constant.CommandPresentationConstants.CompositionPolicy;
import com.nnm.bot.core.plugin.constant.CommandPresentationConstants.InteractionPolicy;
import jakarta.annotation.Resource;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Component;

/** 将已渲染的正文和操作转换为候选会话能发送的消息。只读能力，不选机器人、不申请额度、不上传素材。 */
@Component
public class ReplyPlanner {
    /** 从候选渠道读取会话能力。 */
    @Resource
    private BotMessageSenderRouter botMessageSenderRouter;
    /** 限定逻辑消息、操作和出站内容的规模。 */
    @Resource
    private ReplyProperties replyProperties;

    /**
     * 将命令内容编排为平台消息。发送额度由路由实际认领。
     *
     * @param botMessageContext 候选会话。
     * @param configuration 当前命令的呈现配置。
     * @param commandResult 已完成渲染的命令结果。
     * @return 回复方案，当前会话无法承载时为空。
     */
    public Optional<List<ResponsePlan>> plan(BotMessageContext botMessageContext,
        CommandExecutionConfigurationDTO configuration, CommandResult commandResult) {
        ReplyTarget replyTarget = target(botMessageContext, commandResult.shouldMentionInvoker(configuration));
        PresentationPolicy presentation = PresentationPolicy.defaults();
        List<ReplyBlock> blocks =
            commandResult.blocks().stream().filter(block -> !(block instanceof ReplyBlock.Actions)).toList();
        List<ReplyBlock.Actions> actionGroups = commandResult.blocks().stream()
            .filter(ReplyBlock.Actions.class::isInstance).map(ReplyBlock.Actions.class::cast).toList();
        if (blocks.stream().anyMatch(ReplyBlock.HtmlData.class::isInstance))
            throw new SystemException(CommandErrorCode.DELIVERY_PLAN_INVALID,
                "HTML data must be rendered before reply planning");
        if (replyProperties.getMaxLogicalMessages() < 1
            || commandResult.blocks().size() > replyProperties.getMaxBlocks())
            throw new SystemException(CommandErrorCode.DELIVERY_PLAN_INVALID, "Reply message/block limit exceeded");
        if (replyProperties.getMaxPlatformMessages() < 1)
            return Optional.empty();
        ReplyMessage reply = new ReplyMessage(blocks, actionGroups, CompositionPolicy.REQUIRE_SINGLE);
        return candidates(replyTarget, presentation, reply, 0).stream().findFirst().map(candidate -> {
            List<ResponsePlan> plans = List.of(candidate.plan());
            validateText(plans);
            return plans;
        });
    }

    /**
     * 返回方案。
     *
     * @param target 当前操作使用的回复目标
     * @param presentation 呈现
     * @param replies 回复
     * @return 匹配到的结果，找不到时为空
     */
    public Optional<List<ResponsePlan>> plan(ReplyTarget target, PresentationPolicy presentation,
        List<ReplyMessage> replies) {
        if (replies.size() > replyProperties.getMaxLogicalMessages()
            || replies.stream().mapToInt(reply -> reply.blocks().size()).sum() > replyProperties.getMaxBlocks()) {
            throw new SystemException(CommandErrorCode.DELIVERY_PLAN_INVALID, "Reply message/block limit exceeded");
        }
        if (replies.stream().mapToInt(ReplyMessage::actionCount).sum() > replyProperties.getMaxActions()) {
            throw new SystemException(CommandErrorCode.DELIVERY_PLAN_INVALID, "Reply action limit exceeded");
        }
        List<List<Candidate>> choices = new ArrayList<>();
        for (int index = 0; index < replies.size(); index++) {
            List<Candidate> candidates = candidates(target, presentation, replies.get(index), index);
            if (candidates.isEmpty())
                return Optional.empty();
            choices.add(candidates);
        }
        // 后缀最小条数避免贪心选择误判整组不可发。
        int[] minimumRemaining = new int[choices.size() + 1];
        for (int index = choices.size() - 1; index >= 0; index--) {
            minimumRemaining[index] = minimumRemaining[index + 1]
                + choices.get(index).stream().mapToInt(Candidate::messages).min().orElseThrow();
        }
        List<ResponsePlan> plans = new ArrayList<>();
        int used = 0;
        for (int index = 0; index < choices.size(); index++) {
            Candidate chosen = null;
            for (Candidate candidate : choices.get(index)) {
                int required = used + candidate.messages() + minimumRemaining[index + 1];
                if (required <= replyProperties.getMaxPlatformMessages() && target.canReserve(required)) {
                    chosen = candidate;
                    break;
                }
            }
            if (chosen == null)
                return Optional.empty();
            plans.add(chosen.plan());
            used += chosen.messages();
        }
        validateText(plans);
        return Optional.of(List.copyOf(plans));
    }

    /** 优先原样保留正文和交互。只有图片、文字、链接等实际内容都无法交付时才放弃这个目标。 */
    private List<Candidate> candidates(ReplyTarget target, PresentationPolicy presentation, ReplyMessage reply,
        int index) {
        if (reply.actionCount() > replyProperties.getMaxActions())
            throw new SystemException(CommandErrorCode.DELIVERY_PLAN_INVALID, "Reply action limit exceeded");
        InteractionPolicy interaction = presentation.interaction();
        if (interaction == InteractionPolicy.DISABLED
            && reply.actionGroups().stream().flatMap(group -> group.items().stream()).anyMatch(ReplyAction::required))
            return List.of();
        CompositionPolicy composition =
            reply.composition() == null ? CompositionPolicy.REQUIRE_SINGLE : reply.composition();
        List<Candidate> candidates = new ArrayList<>();
        List<List<PlannedReplyAction>> choices = actionChoices(target, reply, interaction);
        for (List<ReplyBlock> content : contentChoices(target, reply.blocks())) {
            for (List<PlannedReplyAction> actions : choices) {
                if (!keyboardFits(actions))
                    continue;
                List<ReplyBlock> blocks = appendActionText(content, actions);
                List<PartKind> kinds = kinds(blocks, actions);
                if (!kinds.stream().allMatch(kind -> supported(target, kind)))
                    continue;
                boolean together = single(target, blocks, kinds);
                if (!together && (composition == CompositionPolicy.REQUIRE_SINGLE || kinds.contains(PartKind.KEYBOARD)))
                    continue;
                ResponsePlan plan = new ResponsePlan(index, 0, blocks, actions, target.mentionUserId(), composition);
                candidates.add(new Candidate(plan, together ? 1 : partition(target, plan).size()));
            }
        }
        if (composition == CompositionPolicy.PREFER_SINGLE)
            candidates.sort(Comparator.comparing(candidate -> candidate.messages() != 1));
        return candidates;
    }

    /** 在校验组合前展开 Markdown 的纯文字版本，普通渠道无需声明 Markdown 能力。 */
    private List<List<ReplyBlock>> contentChoices(ReplyTarget target, List<ReplyBlock> blocks) {
        if (blocks.stream().noneMatch(Markdown.class::isInstance))
            return List.of(blocks);
        List<List<ReplyBlock>> choices = new ArrayList<>(2);
        if (target.supports(BotChannelCapability.MARKDOWN_MESSAGE))
            choices.add(blocks);
        if (target.supports(BotChannelCapability.TEXT_MESSAGE)) {
            List<ReplyBlock> plain = new ArrayList<>(blocks.size());
            for (ReplyBlock block : blocks) {
                if (block instanceof Markdown markdown) {
                    String fallback = markdown.plainTextContent();
                    if (fallback.isBlank())
                        return choices;
                    plain.add(new Text(fallback));
                } else {
                    plain.add(block);
                }
            }
            choices.add(plain);
        }
        return choices;
    }

    private record Candidate(ResponsePlan plan, int messages) {
    }

    /**
     * 返回符合当前条件的{@code compile}集合。
     *
     * @param context 当前操作使用的机器人消息上下文
     * @param plans 计划集合
     * @return 匹配到的响应方案列表
     */
    public List<ResponsePlan> compile(BotMessageContext context, List<ResponsePlan> plans) {
        return compile(target(context, false), plans);
    }

    /**
     * 返回符合当前条件的{@code compile}集合。
     *
     * @param target 当前操作使用的回复目标
     * @param plans 计划集合
     * @return 匹配到的响应方案列表
     */
    public List<ResponsePlan> compile(ReplyTarget target, List<ResponsePlan> plans) {
        List<ResponsePlan> compiled = new ArrayList<>();
        for (ResponsePlan plan : plans) {
            if (plan.blocks().stream().anyMatch(ReplyBlock.HtmlData.class::isInstance)) {
                throw new SystemException(CommandErrorCode.DELIVERY_PLAN_INVALID,
                    "HTML data must be rendered before protocol compilation");
            }
            List<PartKind> kinds = kinds(plan.blocks(), plan.actions());
            if (!kinds.stream().allMatch(kind -> supported(target, kind)))
                throw new SystemException(CommandErrorCode.REPLY_CAPABILITY_CHANGED,
                    "Selected conversation no longer supports required content");
            if (single(target, plan.blocks(), kinds)) {
                compiled.add(plan);
            } else {
                if (kinds.contains(PartKind.KEYBOARD))
                    throw new SystemException(CommandErrorCode.REPLY_CAPABILITY_CHANGED,
                        "Selected native keyboard composition is no longer supported");
                if (plan.composition() == CompositionPolicy.REQUIRE_SINGLE) {
                    throw new SystemException(CommandErrorCode.DELIVERY_PLAN_INVALID,
                        "Prepared content cannot be sent as one platform message");
                }
                List<List<ReplyBlock>> parts = partition(target, plan);
                for (int i = 0; i < parts.size(); i++) {
                    compiled.add(new ResponsePlan(plan.logicalMessage(), i, parts.get(i),
                        i == parts.size() - 1 ? plan.actions() : List.of(), i == 0 ? plan.mentionUserId() : null,
                        plan.composition()));
                }
            }
        }
        validateText(compiled);
        if (compiled.size() > replyProperties.getMaxPlatformMessages())
            throw new SystemException(CommandErrorCode.DELIVERY_PLAN_INVALID, "Platform message limit exceeded");
        return List.copyOf(compiled);
    }

    /** 自定义 Markdown 模板独占正文；键盘是独立的交互，不占正文块。 */
    private boolean single(ReplyTarget target, List<ReplyBlock> blocks, List<PartKind> kinds) {
        if (blocks.size() > 1 && blocks.stream()
            .anyMatch(block -> block instanceof Markdown markdown && markdown.message().customTemplateId() != null))
            return false;
        return kinds.size() == 1 || target.supportsComposition(kinds);
    }

    /**
     * 按消息兼容性与组合策略拆分待投递内容块。
     *
     * @param target 当前操作使用的回复目标
     * @param plan 方案
     * @return 匹配到的列表列表
     */
    private List<List<ReplyBlock>> partition(ReplyTarget target, ResponsePlan plan) {
        List<List<ReplyBlock>> parts = new ArrayList<>();
        List<ReplyBlock> current = new ArrayList<>();
        for (ReplyBlock block : plan.blocks()) {
            List<ReplyBlock> combined = new ArrayList<>(current);
            combined.add(block);
            if (!current.isEmpty() && !single(target, combined, kinds(combined, List.of()))) {
                parts.add(mergeText(current));
                current.clear();
            }
            current.add(block);
        }
        if (!current.isEmpty())
            parts.add(mergeText(current));
        return List.copyOf(parts);
    }

    /** 链接和命令只在这里展开一次，已有完整说明的菜单不重复追加内部选择路径。 */
    private List<ReplyBlock> appendActionText(List<ReplyBlock> content, List<PlannedReplyAction> actions) {
        List<ReplyBlock> blocks = new ArrayList<>(content);
        List<String> text = actions.stream().filter(action -> action.presentation().usesText())
            .map(PlannedReplyAction::action).map(ReplyAction::text).toList();
        if (!text.isEmpty())
            blocks.add(new ReplyBlock.Text(String.join("\n", text)));
        return mergeText(blocks);
    }

    /** 规划阶段检查合并后的全部原生按钮，避免素材准备完成后才发现超出五行。 */
    private static boolean keyboardFits(List<PlannedReplyAction> actions) {
        int count = 0;
        for (PlannedReplyAction action : actions) {
            if (action.presentation() != Presentation.NATIVE)
                continue;
            if (++count > BotMessageConstants.MAX_KEYBOARD_BUTTONS
                || action.row() >= BotMessageConstants.MAX_KEYBOARD_ROWS)
                return false;
        }
        return true;
    }

    /** 依次尝试原生操作、可复制文字和仅保留必要操作，具体组合由候选会话校验。 */
    private List<List<PlannedReplyAction>> actionChoices(ReplyTarget target, ReplyMessage reply,
        InteractionPolicy interaction) {
        if (reply.actionGroups().isEmpty())
            return List.of(List.of());
        Presentation preferred = switch (interaction) {
            case DISABLED -> Presentation.OMITTED_DISABLED;
            case COMMAND_TEXT -> Presentation.COMMAND_TEXT;
            case PREFER_NATIVE -> target.supports(BotChannelCapability.NATIVE_KEYBOARD) ? Presentation.NATIVE
                : Presentation.TEXT_FALLBACK;
        };
        List<List<PlannedReplyAction>> choices = new ArrayList<>();
        choices.add(planActionRows(reply.actionGroups(), preferred, false));
        if (preferred == Presentation.NATIVE)
            choices.add(planActionRows(reply.actionGroups(), Presentation.TEXT_FALLBACK, false));
        if (interaction != InteractionPolicy.DISABLED && reply.actionGroups().stream()
            .flatMap(group -> group.items().stream()).anyMatch(action -> !action.required()))
            choices.add(planActionRows(reply.actionGroups(), preferred, true));
        return choices;
    }

    /** 主动卡片的条件已在正文展示，每个操作独占一行，溢出时保留正文而不截断操作对。 */
    public static Optional<BotMessagePart.Keyboard> cardKeyboard(List<ReplyAction> actions) {
        if (actions.isEmpty())
            return Optional.empty();
        List<PlannedReplyAction> planned =
            planActionRows(List.of(new ReplyBlock.Actions(1, actions)), Presentation.NATIVE, false);
        return keyboardFits(planned) ? PlannedReplyAction.keyboard(planned) : Optional.empty();
    }

    /** 每个关联组另起一行。省略的可选按钮不占位置，容量检查和渠道输出共用计算结果。 */
    private static List<PlannedReplyAction> planActionRows(List<ReplyBlock.Actions> groups, Presentation presentation,
        boolean requiredOnly) {
        List<PlannedReplyAction> planned = new ArrayList<>();
        int firstRow = 0;
        for (ReplyBlock.Actions group : groups) {
            int buttons = 0;
            for (ReplyAction action : group.items()) {
                boolean omit = requiredOnly && !action.required() || action instanceof ReplyAction.Command command
                    && command.display().coveredByContent() && presentation.usesText();
                Presentation mode = omit ? Presentation.OMITTED_INFEASIBLE : presentation;
                int row = firstRow + buttons / group.columns();
                if (mode == Presentation.NATIVE)
                    buttons++;
                planned.add(new PlannedReplyAction(action, mode, mode == Presentation.NATIVE ? row : 0));
            }
            firstRow += Math.ceilDiv(buttons, group.columns());
        }
        return List.copyOf(planned);
    }

    /**
     * 合并相邻的纯文本内容块，维持输出顺序。
     *
     * @param source 来源
     * @return 匹配到的回复块列表
     */
    private List<ReplyBlock> mergeText(List<ReplyBlock> source) {
        List<ReplyBlock> blocks = new ArrayList<>();
        for (ReplyBlock block : source) {
            // 提及按原文位置绑定，不能同其他文本拼接后复用原偏移。
            if (block instanceof Text text && text.mentions().isEmpty() && !blocks.isEmpty()
                && blocks.getLast() instanceof Text previous && previous.mentions().isEmpty()) {
                blocks.set(blocks.size() - 1, new ReplyBlock.Text(previous.content() + "\n" + text.content(),
                    previous.copyable() || text.copyable(), List.of()));
            } else
                blocks.add(block);
        }
        return List.copyOf(blocks);
    }

    /** 从已完成转换的正文推导协议能力，路由和发送前复核共用同一份结果。 */
    private List<PartKind> kinds(List<ReplyBlock> blocks, List<PlannedReplyAction> actions) {
        List<PartKind> kinds = new ArrayList<>();
        for (ReplyBlock block : blocks) {
            PartKind kind = kind(block);
            if (kind != PartKind.TEXT || kinds.isEmpty() || kinds.getLast() != PartKind.TEXT)
                kinds.add(kind);
        }
        if (actions.stream().anyMatch(action -> action.presentation() == Presentation.NATIVE))
            kinds.add(PartKind.KEYBOARD);
        return kinds;
    }

    /** 只有正文允许进入渠道组合检查，未解析的业务块应在这里直接报错。 */
    private PartKind kind(ReplyBlock block) {
        return switch (block) {
            case Text ignored -> PartKind.TEXT;
            case ReplyBlock.HtmlData<?> ignored ->
                throw new SystemException(CommandErrorCode.DELIVERY_PLAN_INVALID, "Unrendered HTML data");
            case ReplyBlock.Navigation ignored ->
                throw new SystemException(CommandErrorCode.DELIVERY_PLAN_INVALID, "Unresolved navigation");
            case ReplyBlock.Actions ignored ->
                throw new SystemException(CommandErrorCode.DELIVERY_PLAN_INVALID, "Unplanned reply actions");
            case Image ignored -> PartKind.IMAGE;
            case File ignored -> PartKind.FILE;
            case Markdown ignored -> PartKind.MARKDOWN;
        };
    }

    /**
     * 检查支持的是否满足条件。
     *
     * @param target 当前操作使用的回复目标
     * @param kind 种类
     * @return 检查通过时返回 true
     */
    private boolean supported(ReplyTarget target, PartKind kind) {
        return target.supports(switch (kind) {
            case TEXT -> BotChannelCapability.TEXT_MESSAGE;
            case IMAGE -> BotChannelCapability.IMAGE_MESSAGE;
            case MARKDOWN -> BotChannelCapability.MARKDOWN_MESSAGE;
            case KEYBOARD -> BotChannelCapability.NATIVE_KEYBOARD;
            case FILE -> BotChannelCapability.FILE_MESSAGE;
        });
    }

    /**
     * 返回目标。
     *
     * @param context 当前操作使用的机器人消息上下文
     * @param mentionInvoker 提及{@code Invoker}
     * @return 回复目标
     */
    private ReplyTarget target(BotMessageContext context, boolean mentionInvoker) {
        return new ReplyTarget() {
            /**
             * 判断当前实现是否支持指定能力。
             *
             * @param capability 能力
             * @return 当前实现是否支持指定能力
             */
            @Override
            public boolean supports(BotChannelCapability capability) {
                return botMessageSenderRouter.supports(context, capability);
            }

            /**
             * 判断当前实现是否支持组合。
             *
             * @param kinds 类型集合
             * @return 当前实现是否支持组合
             */
            @Override
            public boolean supportsComposition(List<PartKind> kinds) {
                return botMessageSenderRouter.supportsComposition(context, kinds);
            }

            /**
             * 判断当前条件是否允许预留。
             *
             * @param messages 消息
             * @return 当前条件是否允许预留
             */
            @Override
            public boolean canReserve(int messages) {
                return botMessageSenderRouter.canReserve(context, messages);
            }

            /**
             * 返回提及后台用户标识。
             *
             * @return 对应的提及后台用户标识
             */
            @Override
            public String mentionUserId() {
                return mentionInvoker && context.isGroupMessage() ? context.senderId() : null;
            }
        };
    }

    /**
     * 校验文本。
     *
     * @param plans 计划集合
     */
    private void validateText(List<ResponsePlan> plans) {
        long chars = 0;
        for (ResponsePlan plan : plans) {
            chars += plan.actions().stream().filter(action -> action.presentation() == Presentation.NATIVE)
                .map(PlannedReplyAction::action).mapToLong(action -> action.label().length() + action.value().length())
                .sum();
            for (ReplyBlock block : plan.blocks()) {
                chars += switch (block) {
                    case Text text -> text.content().length();
                    case Markdown markdown -> markdown.plainTextContent().length();
                    default -> 0;
                };
            }
        }
        if (chars > replyProperties.getMaxTextCharacters())
            throw new SystemException(CommandErrorCode.DELIVERY_PLAN_INVALID, "Reply text limit exceeded");
    }
}
