package com.nnm.bot.core.channel.runtime;

import cn.hutool.core.text.CharSequenceUtil;

import com.nnm.bot.core.channel.topology.BotTopologySnapshot.Binding;
import com.nnm.bot.core.channel.topology.BotTopologySnapshot.Scope;
import com.nnm.bot.core.channel.model.BotChannelKey;
import com.nnm.bot.core.channel.model.BotChannelInstanceRecord;
import com.nnm.bot.core.channel.model.BotChannelInstanceMetadata;
import com.nnm.bot.core.channel.topology.BotTopologySnapshot;
import com.nnm.bot.core.channel.model.BotChannelTarget;
import com.nnm.bot.core.channel.registry.BotChannelRegistry;
import com.nnm.bot.core.channel.topology.BotTopologyStore;
import com.nnm.bot.core.channel.constant.BotChannelCapability;
import com.nnm.bot.core.channel.constant.BotChannelStatus;
import com.nnm.bot.core.group.domain.BotGroupBot;
import jakarta.annotation.Resource;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;

/** 共用投递前的实例选择，调用方补充命令与会话专用校验。 */
@Component
public class BotChannelTargetSelector {

    @Resource
    private BotChannelRegistry botChannelRegistry;
    @Resource
    private ObjectProvider<ClusterBotRuntime> clusterProvider;
    @Resource
    private BotTopologyStore botTopologyStore;

    /**
     * 返回符合当前条件的候选项集合。
     *
     * @param groupId 群组标识
     * @return 匹配到的机器人渠道目标列表
     */
    public List<BotChannelTarget> candidates(long groupId) {
        BotTopologySnapshot botTopologySnapshot = botTopologyStore.snapshot();
        return candidatesInternal(botTopologySnapshot.groupBindings(groupId), botTopologySnapshot.metadata(), Set.of(),
            botTopologySnapshot);
    }

    /**
     * 返回符合当前条件的候选项集合。
     *
     * @param groupId 群组标识
     * @param bindings 绑定集合
     * @return 匹配到的机器人渠道目标列表
     */
    public List<BotChannelTarget> candidates(long groupId, List<Binding> bindings) {
        BotTopologySnapshot snapshot = botTopologyStore.snapshot();
        return candidatesInternal(bindings.stream().map(BotTopologySnapshot.Binding::entity)
            .filter(binding -> binding.getGroupId() == groupId).toList(), snapshot.metadata(), Set.of(), snapshot);
    }

    /**
     * 发送前只复核已选中的会话和实例，避免再次探测同群其他实例的租约。
     *
     * @param groupId 选择时的逻辑群组。
     * @param key 选中的平台与机器人账号。
     * @param scopeKey 选中的平台群标识。
     * @return 该绑定仍启用且实例已连接、仍由本节点持有时为真。
     */
    public boolean isGroupTargetAvailable(long groupId, BotChannelKey key, String scopeKey) {
        BotTopologySnapshot snapshot = botTopologyStore.snapshot();
        Long instanceId = snapshot.instanceIds().get(key);
        if (instanceId == null || !snapshot.enabled(groupId))
            return false;
        Binding binding = snapshot.scopes().get(new Scope(instanceId, key.platform().name(), scopeKey));
        BotChannelInstanceMetadata instance = snapshot.metadata().get(instanceId);
        return binding != null && binding.groupId() == groupId && binding.enabled() && instance != null
            && instance.enabled() && isLocalConnected(key, clusterProvider.getObject());
    }

    /**
     * 返回符合当前条件的候选项集合。
     *
     * @param values 值集合
     * @param records 记录集合
     * @return 匹配到的机器人渠道目标列表
     */
    public List<BotChannelTarget> candidates(List<BotGroupBot> values, Map<Long, BotChannelInstanceRecord> records) {
        return candidates(values, records, Set.of());
    }

    /**
     * 返回符合当前条件的候选项集合。
     *
     * @param values 值集合
     * @param records 记录集合
     * @param requiredCapabilities 必需的能力集合
     * @return 匹配到的机器人渠道目标列表
     */
    public List<BotChannelTarget> candidates(List<BotGroupBot> values, Map<Long, BotChannelInstanceRecord> records,
        Set<BotChannelCapability> requiredCapabilities) {
        Map<Long, BotChannelInstanceMetadata> metadata = records.entrySet().stream()
            .collect(Collectors.toMap(Map.Entry::getKey, entry -> BotChannelInstanceMetadata.of(entry.getValue())));
        return candidatesInternal(values, metadata, requiredCapabilities, botTopologyStore.snapshot());
    }

    /**
     * 返回候选项。
     *
     * @param groupIds 组标识集合
     * @return 按键组织的列表映射
     */
    public Map<Long, List<BotChannelTarget>> candidates(Collection<Long> groupIds) {
        if (groupIds.isEmpty())
            return Map.of();
        BotTopologySnapshot snapshot = botTopologyStore.snapshot();
        return candidatesInternal(groupIds.stream().flatMap(id -> snapshot.groupBindings(id).stream()).toList(),
            snapshot.metadata(), Set.of(), snapshot).stream()
            .collect(Collectors.groupingBy(target -> target.binding().getGroupId()));
    }

    /**
     * 判断当前实现是否支持指定能力。
     *
     * @param botChannelTarget 机器人渠道目标
     * @param capabilities 能力集合
     * @return 当前实现是否支持指定能力
     */
    public boolean supports(BotChannelTarget botChannelTarget, Set<BotChannelCapability> capabilities) {
        return capabilities.stream()
            .allMatch(capability -> botChannelRegistry.supports(botChannelTarget.key(), capability));
    }

    /**
     * 返回符合当前条件的候选项{@code Internal}集合。
     *
     * @param values 值集合
     * @param records 记录集合
     * @param requiredCapabilities 必需的能力集合
     * @param topologySnapshot 拓扑快照
     * @return 匹配到的机器人渠道目标列表
     */
    private List<BotChannelTarget> candidatesInternal(List<BotGroupBot> values,
        Map<Long, BotChannelInstanceMetadata> records, Set<BotChannelCapability> requiredCapabilities,
        BotTopologySnapshot topologySnapshot) {
        ClusterBotRuntime cluster = clusterProvider.getObject();
        return values.stream().filter(BotGroupBot::isEnabled)
            .filter(binding -> topologySnapshot.enabled(binding.getGroupId()))
            .sorted(Comparator.comparingInt(BotGroupBot::getReplyPriority).thenComparing(BotGroupBot::getId))
            .map(binding -> {
                BotChannelInstanceMetadata record = records.get(binding.getBotInstanceId());
                if (record == null || !record.enabled() || !record.platform().name().equals(binding.getPlatform())
                    || CharSequenceUtil.isBlank(binding.getScopeKey())) {
                    return null;
                }
                return new BotChannelTarget(binding, record);
            }).filter(Objects::nonNull).filter(target -> isLocalConnected(target.key(), cluster))
            .filter(target -> supports(target, requiredCapabilities)).toList();
    }

    /**
     * 判断本地{@code Connected}是否成立。
     *
     * @param key 用于检索或存储的键
     * @param cluster 集群
     * @return 本地{@code Connected}是否成立
     */
    private boolean isLocalConnected(BotChannelKey key, ClusterBotRuntime cluster) {
        return botChannelRegistry.find(key).filter(snapshot -> snapshot.status() == BotChannelStatus.CONNECTED)
            .isPresent() && cluster.isLocalOwner(key);
    }
}
