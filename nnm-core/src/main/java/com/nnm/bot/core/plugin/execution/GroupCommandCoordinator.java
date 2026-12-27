package com.nnm.bot.core.plugin.execution;

import com.nnm.bot.core.plugin.api.PagedCommand;
import com.nnm.bot.core.plugin.api.CommandPage;
import cn.hutool.core.util.StrUtil;
import com.nnm.bot.common.digest.Sha256;
import com.nnm.bot.core.channel.constant.BotPlatform;
import com.nnm.bot.core.group.domain.BotGroupMember;
import com.nnm.bot.core.group.service.BotGroupCommandContext;
import com.nnm.bot.core.group.service.BotGroupCommandContextResolver;
import com.nnm.bot.core.group.service.BotGroupMemberIdentityResolver;
import com.nnm.bot.core.messaging.model.BotMessageContext;
import com.nnm.bot.core.plugin.api.CommandInvocation;
import com.nnm.bot.core.plugin.constant.SystemCommandCodes;
import jakarta.annotation.Resource;
import java.util.Locale;
import java.util.Optional;
import org.springframework.stereotype.Component;

/**
 * 管理单节点上的群命令入口、回执关联与原子认领。
 */
@Component
public class GroupCommandCoordinator {

    @Resource
    private BotGroupCommandContextResolver botGroupCommandContextResolver;
    @Resource
    private BotGroupMemberIdentityResolver botGroupMemberIdentityResolver;
    @Resource
    private CommandReceiptRegistry commandReceiptRegistry;

    /**
     * 获取当前群组和成员视图，作为随后身份判断与同群回执关联的依据。
     *
     * @param match 已匹配的入站消息。
     * @return 仍有有效来源的命令；排队期间群组解绑或停用时为空。
     */
    public Optional<CommandMatch> prepare(CommandMatch match) {
        BotMessageContext botMessageContext = match.invocation().context();
        if (botMessageContext.execution() != null)
            return isSourceAllowed(botMessageContext) ? Optional.of(match) : Optional.empty();
        CommandExecutionContext groupView = botGroupCommandContextResolver.executionView(botMessageContext);
        if (botMessageContext.isGroupMessage() && groupView.groupView() == null)
            return Optional.empty();
        CommandExecutionContext view = groupView.groupView() == null
            || botGroupCommandContextResolver.connectedPlatforms(groupView.groupView().id()).size() < 2
                ? groupView
                : new CommandExecutionContext(groupView.groupView(), groupView.bindingView(), groupView.bindings(),
                    CommandExecutionContext.Member.of(botGroupMemberIdentityResolver
                        .findByContext(groupView.groupView().id(), botMessageContext).orElse(null)));
        BotMessageContext prepared = botMessageContext.withExecution(view);
        if (!isSourceAllowed(prepared))
            return Optional.empty();
        return Optional.of(new CommandMatch(match.command(), new CommandInvocation(prepared,
            match.invocation().commandCode(), match.invocation().matchedAlias(), match.invocation().arguments())));
    }

    /** @param context 原入站消息；@return 是否仍符合最新的群组准入条件。 */
    public boolean isSourceAllowed(BotMessageContext context) {
        return botGroupCommandContextResolver.isSourceAllowed(context);
    }

    /**
     * 两个渠道同时在线时，未确认配对的普通消息只走 OneBot。QQ 绑定申请始终从官方入口进入。
     *
     * @param match 已匹配的命令
     * @return 当前回执应忽略时为真
     */
    public boolean shouldIgnore(CommandMatch match) {
        return shouldIgnore(match, false);
    }

    /**
     * 准备可能耗时，写事务前用最新渠道状态和身份重新判断官方回执是否仍可执行。
     *
     * @param match 已认领的命令
     * @return 当前回执应忽略时为真
     */
    public boolean shouldIgnoreAfterPreparation(CommandMatch match) {
        return shouldIgnore(match, true);
    }

    /**
     * 判断当前状态是否应当忽略。
     *
     * @param match 匹配结果
     * @param fresh {@code fresh}
     * @return 当前状态是否应当忽略
     */
    private boolean shouldIgnore(CommandMatch match, boolean fresh) {
        BotMessageContext context = match.invocation().context();
        if (SystemCommandCodes.BIND.equals(normalizeCommand(match.invocation().commandCode()))) {
            return context.platform() != BotPlatform.QQ_OFFICIAL || !context.isGroupMessage();
        }
        if (context.channelOnly() || context.platform() != BotPlatform.QQ_OFFICIAL || !context.isGroupMessage()) {
            return false;
        }
        return botGroupCommandContextResolver.resolve(context).filter(group -> botGroupCommandContextResolver
            .hasCapableOneBot(group.group().getId(), match.command().configuration().policy().capableInstanceIds()))
            .map(group -> {
                long groupId = group.group().getId();
                return (fresh ? botGroupMemberIdentityResolver.findEligibleMember(groupId, context)
                    : botGroupMemberIdentityResolver.findByContext(groupId, context).filter(BotGroupMember::isEnabled)
                        .filter(BotGroupMember::hasQqBinding))
                    .isEmpty();
            }).orElse(false);
    }

    /**
     * 返回{@code observe}。
     *
     * @param match 匹配结果
     * @return 命令匹配结果
     */
    public CommandMatch observe(CommandMatch match) {
        BotMessageContext context = match.invocation().context();
        if (context.channelOnly())
            return match;
        BotGroupCommandContext group = botGroupCommandContextResolver.resolve(context).orElse(null);
        if (group == null || botGroupCommandContextResolver.connectedPlatforms(group.group().getId()).size() < 2) {
            return match;
        }
        String fingerprint = correlationFingerprint(group, match);
        String id = commandReceiptRegistry.observeLocal(fingerprint, context);
        BotMessageContext correlated = context.withDispatchId(id);
        commandReceiptRegistry.register(id, correlated);
        return new CommandMatch(match.command(), new CommandInvocation(correlated, match.invocation().commandCode(),
            match.invocation().matchedAlias(), match.invocation().arguments()));
    }

    /**
     * 检查{@code claim}是否满足条件。
     *
     * @param context 当前操作使用的机器人消息上下文
     * @return 检查通过时返回 true
     */
    public boolean claim(BotMessageContext context) {
        // 分组单 owner 保证这些线程同处一个 JVM；不再把轮次或原生消息 ID 写入 Redis。
        return commandReceiptRegistry.claimLocal(context);
    }

    /**
     * 判断重放是否成立。
     *
     * @param context 当前操作使用的机器人消息上下文
     * @return 重放是否成立
     */
    public boolean isReplay(BotMessageContext context) {
        return commandReceiptRegistry.isReplay(context);
    }

    /**
     * 根据命令、会话和消息信息生成跨渠道去重指纹。
     *
     * @param group 组
     * @param match 匹配结果
     * @return 关联指纹文本
     */
    private String correlationFingerprint(BotGroupCommandContext group, CommandMatch match) {
        BotMessageContext context = match.invocation().context();
        String command = normalizeCommand(match.invocation().commandCode());
        BotGroupMember member =
            botGroupMemberIdentityResolver.findByContext(group.group().getId(), context).orElse(null);
        String sender =
            !SystemCommandCodes.BIND.equals(command) && member != null && member.isEnabled() && member.hasQqBinding()
                ? "member:" + member.getId() : "native:" + context.platform().name() + ":" + context.senderId();
        // 同一筛选条件的不同页是独立请求，跨渠道去重不能吞掉紧接着的翻页。
        String arguments = StrUtil.trimToEmpty(match.invocation().arguments());
        if (match.command().plugin() instanceof PagedCommand) {
            int page = CommandPage.requested(match.invocation());
            if (page > 1)
                arguments += " 第" + page + "页";
        }
        return Sha256.hex(encodeComponents(Long.toString(group.group().getId()), sender, command, arguments));
    }

    /**
     * 规范化命令。
     *
     * @param command 命令
     * @return 规范化命令文本
     */
    private static String normalizeCommand(String command) {
        return command == null ? "" : command.strip().toLowerCase(Locale.ROOT);
    }

    /**
     * 返回平台原生身份。
     *
     * @param context 当前操作使用的机器人消息上下文
     * @return 平台原生身份文本
     */
    static String nativeIdentity(BotMessageContext context) {
        if (StrUtil.isBlank(context.messageId()))
            return null;
        return Sha256.hex(encodeComponents(context.platform().name(), context.scope().name(), context.botAccountId(),
            context.conversationId(), context.messageId()));
    }

    /**
     * 编码组件。
     *
     * @param components 组件
     * @return 编码组件文本
     */
    private static String encodeComponents(String... components) {
        StringBuilder encoded = new StringBuilder();
        for (String component : components) {
            if (component == null) {
                encoded.append("-1:");
            } else {
                encoded.append(component.length()).append(':').append(component);
            }
        }
        return encoded.toString();
    }

}
