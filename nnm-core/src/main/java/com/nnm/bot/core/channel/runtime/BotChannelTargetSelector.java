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
    private BotChannelRegistry registry;
    @Resource
    private ObjectProvider<ClusterBotRuntime> clusterProvider;
    @Resource
    private BotTopologyStore topology;

    public List<BotChannelTarget> candidates(long groupId) {
        BotTopologySnapshot snapshot = topology.snapshot();
        return candidatesInternal(snapshot.groupBindings(groupId), snapshot.metadata(), Set.of(), snapshot);
    }

    public List<BotChannelTarget> candidates(long groupId, List<Binding> bindings) {
        BotTopologySnapshot snapshot = topology.snapshot();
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
        BotTopologySnapshot snapshot = topology.snapshot();
        Long instanceId = snapshot.instanceIds().get(key);
        if (instanceId == null || !snapshot.enabled(groupId))
            return false;
        Binding binding = snapshot.scopes().get(new Scope(instanceId, key.platform().name(), scopeKey));
        BotChannelInstanceMetadata instance = snapshot.metadata().get(instanceId);
        return binding != null && binding.groupId() == groupId && binding.enabled() && instance != null
            && instance.enabled() && isLocalConnected(key, clusterProvider.getObject());
    }

    public List<BotChannelTarget> candidates(List<BotGroupBot> values, Map<Long, BotChannelInstanceRecord> records) {
        return candidates(values, records, Set.of());
    }

    public List<BotChannelTarget> candidates(List<BotGroupBot> values, Map<Long, BotChannelInstanceRecord> records,
        Set<BotChannelCapability> requiredCapabilities) {
        Map<Long, BotChannelInstanceMetadata> metadata = records.entrySet().stream()
            .collect(Collectors.toMap(Map.Entry::getKey, entry -> BotChannelInstanceMetadata.of(entry.getValue())));
        return candidatesInternal(values, metadata, requiredCapabilities, topology.snapshot());
    }

    public Map<Long, List<BotChannelTarget>> candidates(Collection<Long> groupIds) {
        if (groupIds.isEmpty())
            return Map.of();
        BotTopologySnapshot snapshot = topology.snapshot();
        return candidatesInternal(groupIds.stream().flatMap(id -> snapshot.groupBindings(id).stream()).toList(),
            snapshot.metadata(), Set.of(), snapshot).stream()
            .collect(Collectors.groupingBy(target -> target.binding().getGroupId()));
    }

    public boolean supports(BotChannelTarget target, Set<BotChannelCapability> capabilities) {
        return capabilities.stream().allMatch(capability -> registry.supports(target.key(), capability));
    }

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

    private boolean isLocalConnected(BotChannelKey key, ClusterBotRuntime cluster) {
        return registry.find(key).filter(snapshot -> snapshot.status() == BotChannelStatus.CONNECTED).isPresent()
            && cluster.isLocalOwner(key);
    }
}
