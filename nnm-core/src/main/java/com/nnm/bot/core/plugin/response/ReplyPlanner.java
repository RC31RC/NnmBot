package com.nnm.bot.core.plugin.response;

import com.nnm.bot.common.error.SystemException;
import com.nnm.bot.core.plugin.constant.CommandExecutionConstants.CommandErrorCode;
import com.nnm.bot.core.plugin.api.ReplyBlock.File;
import com.nnm.bot.core.plugin.api.ReplyBlock.Image;
import com.nnm.bot.core.plugin.api.ReplyBlock.Markdown;
import com.nnm.bot.core.plugin.api.ReplyBlock.Text;
import com.nnm.bot.core.config.ReplyProperties;
import com.nnm.bot.core.channel.constant.BotChannelCapability;
import com.nnm.bot.core.channel.constant.BotPlatform;
import com.nnm.bot.core.messaging.model.BotMessageContext;
import com.nnm.bot.core.messaging.constant.BotMessageConstants.PartKind;
import com.nnm.bot.core.messaging.sender.BotMessageSenderRouter;
import com.nnm.bot.core.plugin.api.CommandExecutionConfigurationDTO;
import com.nnm.bot.core.plugin.api.CommandResult;
import com.nnm.bot.core.plugin.constant.CommandPresentationConstants.CompositionPolicy;
import com.nnm.bot.core.plugin.constant.CommandPresentationConstants.InteractionPolicy;
import com.nnm.bot.core.plugin.api.PresentationPolicy;
import com.nnm.bot.core.plugin.constant.CommandDeliveryConstants.Presentation;
import com.nnm.bot.core.plugin.api.ReplyAction;
import com.nnm.bot.core.plugin.api.ReplyBlock;
import com.nnm.bot.core.plugin.api.ReplyMessage;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import com.nnm.bot.core.messaging.model.BotMarkdownMessage;

/** 候选评估只读元数据；所有渲染和上传都在选定实例后进行。 */
@Component
public class ReplyPlanner {
    @Resource
    private BotMessageSenderRouter botMessageSenderRouter;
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
        ReplyTarget replyTarget = target(botMessageContext, configuration.mentionInvoker());
        PresentationPolicy presentation = PresentationPolicy.defaults();
        List<ReplyBlock> blocks =
            commandResult.blocks().stream().filter(block -> !(block instanceof ReplyBlock.Actions)).toList();
        List<ReplyBlock.Actions> actionGroups = commandResult.blocks().stream()
            .filter(ReplyBlock.Actions.class::isInstance).map(ReplyBlock.Actions.class::cast).toList();
        // 在渠道降级前校验正文按钮和关联操作的总量。
        int buttonCount = blocks.stream().filter(Markdown.class::isInstance).map(Markdown.class::cast)
            .mapToInt(block -> block.message().buttons().size()).sum();
        if (buttonCount + actionGroups.stream().mapToInt(group -> group.items().size()).sum() > replyProperties
            .getMaxActions())
            throw new SystemException(CommandErrorCode.DELIVERY_PLAN_INVALID, "Reply action limit exceeded");
        if (blocks.stream().anyMatch(ReplyBlock.HtmlData.class::isInstance))
            throw new SystemException(CommandErrorCode.DELIVERY_PLAN_INVALID,
                "HTML data must be rendered before reply planning");
        if (replyProperties.getMaxLogicalMessages() < 1
            || commandResult.blocks().size() > replyProperties.getMaxBlocks())
            throw new SystemException(CommandErrorCode.DELIVERY_PLAN_INVALID, "Reply message/block limit exceeded");
        if (replyProperties.getMaxPlatformMessages() < 1)
            return Optional.empty();
        boolean literalContent = botMessageContext.platform() == BotPlatform.QQ_OFFICIAL
            && blocks.stream().anyMatch(block -> block instanceof Text text && text.copyable());
        // 纯文本回复的导航使用独立键盘，正文内已有的 Markdown 按钮转成命令文字。
        InteractionPolicy markdownInteraction =
            literalContent ? InteractionPolicy.COMMAND_TEXT : presentation.interaction();
        List<ReplyBlock> adaptedBlocks = adaptMarkdownButtons(replyTarget, blocks, markdownInteraction);
        if (literalContent) {
            adaptedBlocks = adaptedBlocks.stream()
                .map(block -> block instanceof Markdown markdown ? new Text(markdown.plainTextContent()) : block)
                .toList();
        }
        ReplyMessage reply = new ReplyMessage(adaptedBlocks, actionGroups, CompositionPolicy.REQUIRE_SINGLE);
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

    /**
     * 返回符合当前条件的候选项集合。
     *
     * @param target 当前操作使用的回复目标
     * @param presentation 呈现
     * @param reply 回复
     * @param index 待处理元素的位置
     * @return 匹配到的候选列表
     */
    private List<Candidate> candidates(ReplyTarget target, PresentationPolicy presentation, ReplyMessage reply,
        int index) {
        if (reply.actionCount() > replyProperties.getMaxActions())
            throw new SystemException(CommandErrorCode.DELIVERY_PLAN_INVALID, "Reply action limit exceeded");
        int markdownButtons = reply.blocks().stream().filter(Markdown.class::isInstance).map(Markdown.class::cast)
            .mapToInt(block -> block.message().buttons().size()).sum();
        if (markdownButtons > replyProperties.getMaxActions())
            throw new SystemException(CommandErrorCode.DELIVERY_PLAN_INVALID, "Markdown action limit exceeded");
        InteractionPolicy interaction = presentation.interaction();
        if (interaction == InteractionPolicy.DISABLED
            && reply.actionGroups().stream().flatMap(group -> group.items().stream()).anyMatch(ReplyAction::required))
            return List.of();
        CompositionPolicy composition =
            reply.composition() == null ? CompositionPolicy.REQUIRE_SINGLE : reply.composition();
        List<Candidate> candidates = new ArrayList<>();
        boolean hasMarkdown = reply.blocks().stream().anyMatch(Markdown.class::isInstance);
        for (boolean plainMarkdown : hasMarkdown ? List.of(false, true) : List.of(false)) {
            for (List<PlannedReplyAction> actions : actionChoices(target, reply, interaction, plainMarkdown)) {
                List<ReplyBlock> blocks = blocks(reply, actions, plainMarkdown);
                List<PartKind> kinds = kinds(target, blocks, actions, plainMarkdown);
                if (!kinds.stream().allMatch(kind -> supported(target, kind))
                    || !plainMarkdown && !keyboardFits(blocks, actions))
                    continue;
                ResponsePlan plan =
                    new ResponsePlan(index, 0, blocks, actions, target.mentionUserId(), composition, plainMarkdown);
                if (actions.stream().anyMatch(action -> action.presentation() == Presentation.NATIVE)
                    && !single(target, plan))
                    continue;
                Candidate candidate = new Candidate(plan, partition(target, plan).size());
                if (composition == CompositionPolicy.REQUIRE_SINGLE && candidate.messages() != 1)
                    continue;
                if (!candidates.contains(candidate))
                    candidates.add(candidate);
            }
        }
        // 稳定排序保留同等组合下的展示顺序；PREFER_SINGLE 优先完整单条，其次才按格式拆分。
        if (composition == CompositionPolicy.PREFER_SINGLE) {
            candidates.sort(Comparator.comparing(candidate -> candidate.messages() != 1));
        }
        return List.copyOf(candidates);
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
            if (!kinds(target, plan.blocks(), plan.actions(), plan.plainMarkdown()).stream()
                .allMatch(kind -> supported(target, kind))) {
                throw new SystemException(CommandErrorCode.REPLY_CAPABILITY_CHANGED,
                    "Selected conversation no longer supports required content");
            }
            if (plan.actions().stream().anyMatch(action -> action.presentation() == Presentation.NATIVE)
                && !single(target, plan)) {
                throw new SystemException(CommandErrorCode.REPLY_CAPABILITY_CHANGED,
                    "Selected native keyboard composition is no longer supported");
            }
            if (single(target, plan)) {
                compiled.add(plan);
            } else {
                if (plan.composition() == CompositionPolicy.REQUIRE_SINGLE) {
                    throw new SystemException(CommandErrorCode.DELIVERY_PLAN_INVALID,
                        "Prepared content cannot be sent as one platform message");
                }
                List<List<ReplyBlock>> parts = partition(target, plan);
                for (int i = 0; i < parts.size(); i++) {
                    compiled.add(new ResponsePlan(plan.logicalMessage(), i, parts.get(i),
                        i == parts.size() - 1 ? plan.actions() : List.of(), i == 0 ? plan.mentionUserId() : null,
                        plan.composition(), plan.plainMarkdown()));
                }
            }
        }
        validateText(compiled);
        if (compiled.size() > replyProperties.getMaxPlatformMessages())
            throw new SystemException(CommandErrorCode.DELIVERY_PLAN_INVALID, "Platform message limit exceeded");
        return List.copyOf(compiled);
    }

    /**
     * 检查{@code single}是否满足条件。
     *
     * @param target 当前操作使用的回复目标
     * @param plan 方案
     * @return 检查通过时返回 true
     */
    private boolean single(ReplyTarget target, ResponsePlan plan) {
        if (!markdownCombinable(plan.blocks()))
            return false;
        if (plan.actions().stream().anyMatch(action -> action.presentation() == Presentation.NATIVE)) {
            List<PartKind> kinds = new ArrayList<>(kinds(target, plan.blocks(), plan.actions(), plan.plainMarkdown()));
            if (!kinds.contains(PartKind.KEYBOARD))
                kinds.add(PartKind.KEYBOARD);
            return target.supports(BotChannelCapability.NATIVE_KEYBOARD) && target.supportsComposition(kinds);
        }
        return single(target, plan.blocks(), plan.actions(), plan.plainMarkdown());
    }

    /**
     * 检查Markdown{@code Combinable}是否满足条件。
     *
     * @param blocks 内容块
     * @return 检查通过时返回 true
     */
    private boolean markdownCombinable(List<ReplyBlock> blocks) {
        return blocks.size() <= 1 || blocks.stream()
            .noneMatch(block -> block instanceof Markdown markdown && markdown.message().customTemplateId() != null);
    }

    /**
     * 检查{@code single}是否满足条件。
     *
     * @param target 当前操作使用的回复目标
     * @param blocks 内容块
     * @param actions 交互集合
     * @param plainMarkdown 纯文本Markdown
     * @return 检查通过时返回 true
     */
    private boolean single(ReplyTarget target, List<ReplyBlock> blocks, List<PlannedReplyAction> actions,
        boolean plainMarkdown) {
        if (!markdownCombinable(blocks))
            return false;
        List<PartKind> kinds = kinds(target, blocks, actions, plainMarkdown);
        if (kinds.size() == 1)
            return true;
        return target.supportsComposition(kinds);
    }

    /**
     * 按消息兼容性与组合策略拆分待投递内容块。
     *
     * @param target 当前操作使用的回复目标
     * @param plan 方案
     * @return 匹配到的列表列表
     */
    private List<List<ReplyBlock>> partition(ReplyTarget target, ResponsePlan plan) {
        if (single(target, plan))
            return List.of(mergeText(plan.blocks()));
        List<List<ReplyBlock>> parts = new ArrayList<>();
        List<ReplyBlock> current = new ArrayList<>();
        for (ReplyBlock block : plan.blocks()) {
            List<ReplyBlock> combined = new ArrayList<>(current);
            combined.add(block);
            if (!current.isEmpty() && !single(target, combined, List.of(), plan.plainMarkdown())) {
                parts.add(mergeText(current));
                current.clear();
            }
            current.add(block);
        }
        if (!current.isEmpty())
            parts.add(mergeText(current));
        return List.copyOf(parts);
    }

    /**
     * 返回符合当前条件的内容块集合。
     *
     * @param reply 回复
     * @param actions 交互集合
     * @param plainMarkdown 纯文本Markdown
     * @return 匹配到的回复块列表
     */
    private List<ReplyBlock> blocks(ReplyMessage reply, List<PlannedReplyAction> actions, boolean plainMarkdown) {
        List<ReplyBlock> blocks = new ArrayList<>();
        for (ReplyBlock block : reply.blocks()) {
            if (block instanceof Markdown markdown && plainMarkdown) {
                String text = markdown.plainTextContent();
                block = new Markdown(BotMarkdownMessage.content(text).withButtons(markdown.message().buttons()), text);
            }
            blocks.add(block);
        }
        List<String> text = actions.stream().filter(action -> action.presentation().usesText())
            .map(PlannedReplyAction::action).map(ReplyAction::text).toList();
        if (!text.isEmpty())
            blocks.add(new ReplyBlock.Text(String.join("\n", text)));
        return mergeText(blocks);
    }

    /**
     * 根据出站渠道的能力决定是否把 Markdown 按钮降级为文字。
     *
     * @param target 当前操作使用的回复目标
     * @param source 来源
     * @param interaction 交互
     * @return 匹配到的回复块列表
     */
    private List<ReplyBlock> adaptMarkdownButtons(ReplyTarget target, List<ReplyBlock> source,
        InteractionPolicy interaction) {
        List<ReplyBlock> blocks = new ArrayList<>(source.size());
        for (ReplyBlock block : source) {
            if (!(block instanceof Markdown markdown) || markdown.message().buttons().isEmpty()) {
                blocks.add(block);
                continue;
            }
            if (interaction == InteractionPolicy.DISABLED) {
                blocks.add(new Markdown(markdown.message().withoutButtons(), markdown.plainText()));
                continue;
            }
            boolean nativeButtons =
                interaction == InteractionPolicy.PREFER_NATIVE && target.supports(BotChannelCapability.NATIVE_KEYBOARD)
                    && target.supportsComposition(withKeyboard(kinds(target, source, List.of(), false)))
                    && keyboardFits(source, List.of());
            if (nativeButtons) {
                blocks.add(block);
                continue;
            }
            String actions = markdown.message().buttons().stream().map(button -> button.label() + "：" + button.value())
                .reduce((left, right) -> left + "\n" + right).orElse("");
            String content =
                markdown.message().content() == null ? markdown.plainTextContent() : markdown.message().content();
            String plainText = markdown.plainTextContent();
            blocks.add(new Markdown(BotMarkdownMessage.content(content + "\n" + actions), plainText + "\n" + actions));
        }
        return List.copyOf(blocks);
    }

    /** QQ 按块顺延键盘行；规划时先检查整条消息，不能留到上传后才发现超过五行。 */
    private boolean keyboardFits(List<ReplyBlock> blocks, List<PlannedReplyAction> actions) {
        int rows = 0;
        int count = 0;
        for (ReplyBlock block : blocks) {
            if (block instanceof Markdown markdown && !markdown.message().buttons().isEmpty()) {
                rows += markdown.message().buttons().getLast().row() + 1;
                count += markdown.message().buttons().size();
            }
        }
        for (PlannedReplyAction action : actions) {
            if (action.presentation() != Presentation.NATIVE)
                continue;
            count++;
            if (rows + action.row() >= 5)
                return false;
        }
        return rows <= 5 && count <= 25;
    }

    /** 先选渠道呈现方式，再按命令声明的列数规划按钮。可选操作不影响正文投递。 */
    private List<List<PlannedReplyAction>> actionChoices(ReplyTarget target, ReplyMessage reply,
        InteractionPolicy interaction, boolean plainMarkdown) {
        Presentation preferred = switch (interaction) {
            case DISABLED -> Presentation.OMITTED_DISABLED;
            case COMMAND_TEXT -> Presentation.COMMAND_TEXT;
            case PREFER_NATIVE -> target.supports(BotChannelCapability.NATIVE_KEYBOARD)
                && target.supportsComposition(withKeyboard(kinds(target, reply.blocks(), List.of(), plainMarkdown)))
                    ? Presentation.NATIVE : Presentation.TEXT_FALLBACK;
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

    /** 每个关联组另起一行。省略的可选按钮不占位置，容量检查和渠道输出共用计算结果。 */
    private List<PlannedReplyAction> planActionRows(List<ReplyBlock.Actions> groups, Presentation presentation,
        boolean requiredOnly) {
        List<PlannedReplyAction> planned = new ArrayList<>();
        int firstRow = 0;
        for (ReplyBlock.Actions group : groups) {
            int buttons = 0;
            for (ReplyAction action : group.items()) {
                Presentation mode = requiredOnly && !action.required() ? Presentation.OMITTED_INFEASIBLE : presentation;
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
            if (block instanceof Text text && !blocks.isEmpty() && blocks.getLast() instanceof Text previous) {
                blocks.set(blocks.size() - 1, new ReplyBlock.Text(previous.content() + "\n" + text.content(),
                    previous.copyable() || text.copyable()));
            } else
                blocks.add(block);
        }
        return List.copyOf(blocks);
    }

    /**
     * 返回符合当前条件的类型集合。
     *
     * @param target 当前操作使用的回复目标
     * @param blocks 内容块
     * @param actions 交互集合
     * @param plainMarkdown 纯文本Markdown
     * @return 匹配到的部分种类列表
     */
    private List<PartKind> kinds(ReplyTarget target, List<ReplyBlock> blocks, List<PlannedReplyAction> actions,
        boolean plainMarkdown) {
        List<PartKind> kinds = new ArrayList<>();
        for (ReplyBlock block : blocks) {
            PartKind kind = kind(block, plainMarkdown);
            if (kind != PartKind.TEXT || kinds.isEmpty() || kinds.getLast() != PartKind.TEXT)
                kinds.add(kind);
            if (!plainMarkdown && target.supports(BotChannelCapability.NATIVE_KEYBOARD)
                && block instanceof Markdown markdown && !markdown.message().buttons().isEmpty()
                && (kinds.isEmpty() || kinds.getLast() != PartKind.KEYBOARD))
                kinds.add(PartKind.KEYBOARD);
        }
        if (actions.stream().anyMatch(action -> action.presentation() == Presentation.NATIVE)
            && !kinds.contains(PartKind.KEYBOARD))
            kinds.add(PartKind.KEYBOARD);
        return kinds;
    }

    /**
     * 返回包含指定键盘的回复编排器。
     *
     * @param kinds 类型集合
     * @return 匹配到的部分种类列表
     */
    private List<PartKind> withKeyboard(List<PartKind> kinds) {
        List<PartKind> result = new ArrayList<>(kinds);
        if (!result.contains(PartKind.KEYBOARD))
            result.add(PartKind.KEYBOARD);
        return result;
    }

    /**
     * 返回种类。
     *
     * @param block 内容块
     * @param plainMarkdown 纯文本Markdown
     * @return 部分种类
     */
    private PartKind kind(ReplyBlock block, boolean plainMarkdown) {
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
            case Markdown ignored -> plainMarkdown ? PartKind.TEXT : PartKind.MARKDOWN;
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
                    case Markdown markdown -> markdown.plainTextContent().length() + markdown.message().buttons()
                        .stream().mapToInt(button -> button.label().length() + button.value().length()).sum();
                    default -> 0;
                };
            }
        }
        if (chars > replyProperties.getMaxTextCharacters())
            throw new SystemException(CommandErrorCode.DELIVERY_PLAN_INVALID, "Reply text limit exceeded");
    }
}
