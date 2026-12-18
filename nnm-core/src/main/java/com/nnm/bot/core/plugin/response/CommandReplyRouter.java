package com.nnm.bot.core.plugin.response;

import cn.hutool.core.util.StrUtil;
import com.nnm.bot.core.group.constant.BotGroupErrorCode;

import com.nnm.bot.core.group.service.BotGroupCommandContext;
import com.nnm.bot.core.channel.model.BotChannelInstanceMetadata;
import com.nnm.bot.core.channel.model.BotChannelTarget;
import com.nnm.bot.core.channel.port.BotReplyContextProvider;
import com.nnm.bot.core.channel.runtime.BotChannelTargetSelector;
import com.nnm.bot.core.channel.runtime.ClusterBotRuntime;
import com.nnm.bot.core.channel.model.BotChannelKey;
import com.nnm.bot.core.channel.constant.BotChannelErrorCode;
import com.nnm.bot.common.error.BusinessException;
import com.nnm.bot.core.plugin.constant.CommandExecutionConstants.CommandErrorCode;
import com.nnm.bot.core.channel.constant.BotPlatform;
import com.nnm.bot.core.group.domain.BotGroupBot;
import com.nnm.bot.core.group.domain.BotGroupMember;
import com.nnm.bot.core.group.service.BotGroupCommandContextResolver;
import com.nnm.bot.core.group.service.BotGroupMemberIdentityResolver;
import com.nnm.bot.core.group.port.BotGroupMemberIdentityAdapters;
import com.nnm.bot.core.messaging.model.BotMessageContext;
import com.nnm.bot.core.messaging.model.BotMessageSendPermit;
import com.nnm.bot.core.messaging.exception.BotMessageNotSentException;
import com.nnm.bot.core.messaging.sender.BotMessageSenderRouter;
import com.nnm.bot.core.plugin.execution.CommandReceiptRegistry;
import com.nnm.bot.core.plugin.CommandLog;
import com.nnm.bot.core.plugin.api.CommandAccessPolicy;
import com.nnm.bot.core.plugin.api.CommandDescriptor;
import com.nnm.bot.core.plugin.api.CommandExecutionConfigurationDTO;
import com.nnm.bot.core.plugin.api.CommandResult;
import jakarta.annotation.Resource;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;

/** 格式化与发送之前完成实例选择，投递失败后不换实例重试。 */
@Slf4j
@Component
public class CommandReplyRouter {
    /** 核查来源群组及回送候选仍在逻辑群的授权范围内。 */
    @Resource
    private BotGroupCommandContextResolver botGroupCommandContextResolver;
    /** 用已登记的成员标识解析跨渠道发起人。 */
    @Resource
    private BotGroupMemberIdentityResolver botGroupMemberIdentityResolver;
    /** 按群组配置、渠道能力与实例优先级枚举回复目标。 */
    @Resource
    private BotChannelTargetSelector botChannelTargetSelector;
    /** 为候选渠道补齐其协议要求的被动回复上下文。 */
    @Resource
    private List<BotReplyContextProvider> botReplyContextProviders;
    /** 查找同一条命令在其他渠道的入站回执。 */
    @Resource
    private CommandReceiptRegistry commandReceiptRegistry;
    /** 在被动回复上下文中解析目标渠道的成员标识。 */
    @Resource
    private BotGroupMemberIdentityAdapters botGroupMemberIdentityAdapters = BotGroupMemberIdentityAdapters.defaults();
    /** 延迟读取当前执行命令使用的实例授权策略。 */
    @Resource
    private ObjectProvider<CommandAccessPolicy> commandAccessPolicyProvider;
    /** 按目标能力评估业务结果能否编译为渠道消息。 */
    @Resource
    private ReplyPlanner replyPlanner;
    /** 核对候选实例是否由当前进程持有。 */
    @Resource
    private ObjectProvider<ClusterBotRuntime> clusterBotRuntimeProvider;
    /** 检查目标渠道具有可用发送器和相应的发送能力。 */
    @Resource
    private BotMessageSenderRouter botMessageSenderRouter;

    /**
     * 校验命令回复路由器。
     *
     * @param selection 选项
     * @param descriptor 描述符
     */
    public void validate(Selection selection, CommandDescriptor descriptor) {
        BotMessageContext botMessageContext = selection.context();
        if (!botGroupCommandContextResolver.isSourceAllowed(selection.origin()))
            throw new BusinessException(CommandErrorCode.SOURCE_GROUP_UNAVAILABLE);
        BotChannelKey key = new BotChannelKey(botMessageContext.platform(), botMessageContext.botAccountId());
        Optional<BotGroupCommandContext> group = botGroupCommandContextResolver.resolve(botMessageContext);
        boolean available = botMessageContext.isGroupMessage()
            ? group.filter(value -> botChannelTargetSelector.isGroupTargetAvailable(value.group().getId(), key,
                botMessageContext.conversationId())).isPresent()
            : clusterBotRuntimeProvider.getObject().isLocalOwner(key);
        if (!available) {
            throw new BusinessException(BotChannelErrorCode.REPLY_INSTANCE_UNAVAILABLE);
        }
        verifyPairedMention(selection, group);
        CommandAccessPolicy commandAccessPolicy = commandAccessPolicyProvider.getIfAvailable();
        if (descriptor != null && commandAccessPolicy != null && !commandAccessPolicy
            .checkInstance(botMessageContext.platform(), botMessageContext.botAccountId(), descriptor).allowed()) {
            throw new BusinessException(BotChannelErrorCode.REPLY_INSTANCE_UNAVAILABLE);
        }
    }

    /**
     * 返回选取。
     *
     * @param origin 源站
     * @param descriptor 描述符
     * @param configuration 配置
     * @param result 当前操作使用的命令结果
     * @return 选项
     */
    public Selection select(BotMessageContext origin, CommandDescriptor descriptor,
        CommandExecutionConfigurationDTO configuration, CommandResult result) {
        if (!botGroupCommandContextResolver.isSourceAllowed(origin))
            throw new BusinessException(CommandErrorCode.SOURCE_GROUP_UNAVAILABLE);
        Optional<BotGroupCommandContext> group = botGroupCommandContextResolver.resolve(origin);
        if (group.isEmpty()) {
            if (origin.isGroupMessage())
                throw new BusinessException(CommandErrorCode.SOURCE_GROUP_UNAVAILABLE);
            return evaluate(origin, origin, configuration, result)
                .orElseThrow(() -> new BusinessException(BotChannelErrorCode.REPLY_INSTANCE_UNAVAILABLE));
        }
        Long groupId = group.get().group().getId();
        List<BotMessageContext> observed = new ArrayList<>();
        observed.add(origin);
        if (origin.dispatchId() != null)
            observed.addAll(commandReceiptRegistry.receipts(origin.dispatchId()));
        List<BotChannelTarget> candidates =
            origin.execution() == null ? botChannelTargetSelector.availableTargetsForGroup(groupId)
                : botChannelTargetSelector.availableTargetsForBindings(groupId, origin.execution().bindings());
        // 跨渠道提及时才读取当前配对，避免长任务沿用准备阶段已失效的 OpenID。
        BotGroupMember member = configuration.mentionInvoker()
            && candidates.stream().anyMatch(candidate -> candidate.instance().platform() != origin.platform())
                ? currentPairedMember(groupId, origin) : null;
        for (BotChannelTarget candidate : candidates) {
            BotGroupBot binding = candidate.binding();
            BotChannelInstanceMetadata record = candidate.instance();
            boolean samePlatform = record.platform() == origin.platform();
            boolean pairedMention = !samePlatform && configuration.mentionInvoker();
            String sender = samePlatform ? origin.senderId() : senderId(member, record.platform());
            if (pairedMention && StrUtil.isBlank(sender)) {
                continue;
            }
            if (descriptor != null && commandAccessPolicyProvider != null) {
                CommandAccessPolicy accessPolicy = commandAccessPolicyProvider.getIfAvailable();
                if (accessPolicy != null
                    && !accessPolicy.checkInstance(record.platform(), record.botAccountId(), descriptor).allowed()) {
                    continue;
                }
            }
            Optional<BotMessageContext> target =
                observed.stream()
                    .filter(value -> value.platform() == record.platform()
                        && value.botAccountId().equals(record.botAccountId())
                        && value.conversationId().equals(binding.getScopeKey())
                        && (!pairedMention || sender.equals(value.senderId())))
                    .findFirst();
            if (target.isEmpty()) {
                target = botReplyContextProviders.stream().filter(provider -> provider.platform() == record.platform())
                    .findFirst().flatMap(provider -> provider.create(record, binding, origin, sender));
            }
            if (target.isPresent()) {
                BotMessageContext selected =
                    origin.execution() == null ? target.get() : target.get().withExecution(origin.execution());
                Optional<Selection> selection = evaluate(origin, selected, configuration, result);
                if (selection.isPresent())
                    return selection.get();
            }
        }
        throw new BusinessException(BotChannelErrorCode.REPLY_INSTANCE_UNAVAILABLE);
    }

    /**
     * 返回{@code evaluate}。
     *
     * @param origin 源站
     * @param context 当前操作使用的机器人消息上下文
     * @param configuration 配置
     * @param commandResult 命令结果
     * @return 匹配到的结果，找不到时为空
     */
    private Optional<Selection> evaluate(BotMessageContext origin, BotMessageContext context,
        CommandExecutionConfigurationDTO configuration, CommandResult commandResult) {
        String trace = origin.traceId();
        Optional<List<ResponsePlan>> planned = replyPlanner.plan(context, configuration, commandResult);
        if (planned.isEmpty()) {
            log.info("回复渠道候选不可用 trace={} 渠道={} 机器人={} 原因=无法按此渠道能力编排回复", trace, context.platform(),
                context.botAccountId());
            return Optional.empty();
        }
        List<BotMessageSendPermit> permits;
        try {
            permits = botMessageSenderRouter.reserve(context, planned.get().size());
        } catch (BotMessageNotSentException unavailable) {
            log.info("回复渠道候选不可用 trace={} 渠道={} 机器人={} 原因={}", trace, context.platform(), context.botAccountId(),
                CommandLog.reason(unavailable));
            return Optional.empty();
        }
        return Optional.of(new Selection(origin, context, planned.get(), permits));
    }

    /** 保留原群会话，用于在跨实例准备素材后再次检查来源授权。 */
    public record Selection(BotMessageContext origin, BotMessageContext context, List<ResponsePlan> plans,
        List<BotMessageSendPermit> permits) {
        /**
         * 初始化选项持有的状态与依赖。
         *
         * @param origin 源站
         * @param context 当前操作使用的机器人消息上下文
         * @param plans 计划集合
         * @param permits {@code permits}
         */
        public Selection {
            plans = List.copyOf(plans);
            permits = List.copyOf(permits);
        }
    }

    /** 上传素材期间可能解绑或合并成员，发送前以当前身份校验已编排的跨渠道提及。 */
    private void verifyPairedMention(Selection selection, Optional<BotGroupCommandContext> group) {
        if (selection.origin().platform() == selection.context().platform()) {
            return;
        }
        List<String> mentions =
            selection.plans().stream().map(ResponsePlan::mentionUserId).filter(StrUtil::isNotBlank).distinct().toList();
        if (mentions.isEmpty()) {
            return;
        }
        BotGroupMember member =
            group.map(value -> currentPairedMember(value.group().getId(), selection.origin())).orElse(null);
        String current = senderId(member, selection.context().platform());
        if (StrUtil.isBlank(current) || mentions.stream().anyMatch(mention -> !current.equals(mention))) {
            throw new BusinessException(BotGroupErrorCode.MEMBER_RECORD_REQUIRED);
        }
    }

    /**
     * 返回当前{@code Paired}成员。
     *
     * @param groupId 群组标识
     * @param origin 源站
     * @return 机器人业务群成员
     */
    private BotGroupMember currentPairedMember(long groupId, BotMessageContext origin) {
        return botGroupMemberIdentityResolver.findByPlatformIdentity(groupId, origin.platform(), origin.senderId())
            .filter(BotGroupMember::isEnabled).filter(BotGroupMember::hasQqBinding).orElse(null);
    }

    /**
     * 返回发送者标识。
     *
     * @param member 成员
     * @param platform 平台
     * @return 对应的发送者标识
     */
    private String senderId(BotGroupMember member, BotPlatform platform) {
        if (member == null)
            return null;
        return botGroupMemberIdentityAdapters.identity(platform, member);
    }
}
