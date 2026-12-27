package com.nnm.bot.core.group.service;

import com.nnm.bot.core.channel.topology.BotTopologySnapshot.Binding;
import com.nnm.bot.core.channel.model.BotChannelKey;
import com.nnm.bot.core.channel.registry.BotChannelRegistry;
import com.nnm.bot.core.channel.constant.BotChannelStatus;
import com.nnm.bot.core.channel.constant.BotPlatform;
import com.nnm.bot.core.channel.topology.BotTopologyStore;
import com.nnm.bot.core.channel.topology.BotTopologySnapshot.Scope;
import com.nnm.bot.core.channel.topology.BotTopologySnapshot;
import com.nnm.bot.core.plugin.execution.CommandExecutionContext;
import com.nnm.bot.core.messaging.model.BotMessageContext;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Set;
import java.util.Optional;

/**
 * 统一解析消息所属的逻辑群组。 OneBot、QQ 官方机器人和后续渠道都应从这里取得群组边界，避免各命令自行拼接查询条件。
 */
@Component
public class BotGroupCommandContextResolver {

    @Resource
    private BotTopologyStore botTopologyStore;
    @Resource
    private BotChannelRegistry botChannelRegistry;

    /**
     * 解析机器人业务群命令上下文解析器。
     *
     * @param context 当前操作使用的机器人消息上下文
     * @return 匹配到的结果，找不到时为空
     */
    public Optional<BotGroupCommandContext> resolve(BotMessageContext context) {
        if (context == null || !context.isGroupMessage()) {
            return Optional.empty();
        }
        if (context.execution() != null)
            return Optional.ofNullable(context.execution().group());
        return resolve(context, botTopologyStore.snapshot());
    }

    /**
     * 从最新拓扑校验入站来源。已关联的命令必须仍属于同一条群绑定。
     *
     * @param context 入站消息，可能已携带关联所用的执行视图。
     * @return 非群消息或拓扑有效且仍属于启用群组和绑定时为真。
     */
    public boolean isSourceAllowed(BotMessageContext context) {
        if (!context.isGroupMessage())
            return true;
        Binding current =
            botTopologyStore.freshSnapshot().map(snapshot -> activeBinding(context, snapshot)).orElse(null);
        if (current == null)
            return false;
        if (context.execution() == null)
            return true;
        Binding expected = context.execution().bindingView();
        return expected != null && current.id() == expected.id() && current.groupId() == expected.groupId();
    }

    /**
     * 解析机器人业务群命令上下文解析器。
     *
     * @param botMessageContext 机器人消息上下文
     * @param botTopologySnapshot 机器人拓扑快照
     * @return 匹配到的结果，找不到时为空
     */
    private Optional<BotGroupCommandContext> resolve(BotMessageContext botMessageContext,
        BotTopologySnapshot botTopologySnapshot) {
        Binding binding = activeBinding(botMessageContext, botTopologySnapshot);
        return binding == null ? Optional.empty() : Optional.of(
            new BotGroupCommandContext(botTopologySnapshot.groups().get(binding.groupId()).entity(), binding.entity()));
    }

    /**
     * 返回有效绑定。
     *
     * @param context 当前操作使用的机器人消息上下文
     * @param snapshot 快照
     * @return 匹配或构造出的结果，无法取得时返回 null
     */
    private Binding activeBinding(BotMessageContext context, BotTopologySnapshot snapshot) {
        Long instanceId = snapshot.instanceIds().get(new BotChannelKey(context.platform(), context.botAccountId()));
        if (instanceId == null || !snapshot.metadata().get(instanceId).enabled())
            return null;
        Binding binding =
            snapshot.scopes().get(new Scope(instanceId, context.platform().name(), context.conversationId()));
        return binding != null && binding.enabled() && snapshot.enabled(binding.groupId()) ? binding : null;
    }

    /**
     * 返回执行展示视图。
     *
     * @param context 当前操作使用的机器人消息上下文
     * @return 命令执行上下文
     */
    public CommandExecutionContext executionView(BotMessageContext context) {
        BotTopologySnapshot snapshot = botTopologyStore.snapshot();
        BotGroupCommandContext group = context.isGroupMessage() ? resolve(context, snapshot).orElse(null) : null;
        if (group == null)
            return new CommandExecutionContext(null, null, List.of(), null);
        return new CommandExecutionContext(
            BotTopologySnapshot.Group.of(group.group()), BotTopologySnapshot.Binding.of(group.binding()), snapshot
                .bindings().getOrDefault(group.group().getId(), List.of()).stream().filter(Binding::enabled).toList(),
            null);
    }

    /**
     * 读取当前节点上已连接的群绑定。群组实例由拓扑放在同一节点。
     *
     * @param groupId 逻辑群组
     * @return 已连接实例的平台列表，保留同平台多个实例
     */
    public List<BotPlatform> connectedPlatforms(long groupId) {
        return connectedPlatforms(groupId, null);
    }

    /** 只在候选实例已获该命令授权时才将其计为可接管的渠道。 */
    public boolean hasCapableOneBot(long groupId, Set<Long> capableInstanceIds) {
        return !capableInstanceIds.isEmpty()
            && connectedPlatforms(groupId, capableInstanceIds).contains(BotPlatform.ONEBOT);
    }

    /** 关联回执需要全部连接，未配对消息的分流则需要按命令授权过滤。 */
    private List<BotPlatform> connectedPlatforms(long groupId, Set<Long> authorized) {
        BotTopologySnapshot snapshot = botTopologyStore.snapshot();
        return snapshot.bindings().getOrDefault(groupId, List.of()).stream().filter(Binding::enabled)
            .filter(binding -> authorized == null || authorized.contains(binding.botInstanceId()))
            .map(binding -> snapshot.metadata().get(binding.botInstanceId()))
            .filter(instance -> instance != null && instance.enabled())
            .filter(instance -> botChannelRegistry.find(new BotChannelKey(instance.platform(), instance.botAccountId()))
                .filter(channel -> channel.status() == BotChannelStatus.CONNECTED).isPresent())
            .map(instance -> instance.platform()).toList();
    }

}
