package com.nnm.bot.admin.service.bot.channel.impl;

import com.nnm.bot.core.channel.runtime.BotRuntimeStateStore.State;
import com.nnm.bot.admin.service.bot.channel.BotChannelStatusService;
import com.nnm.bot.core.channel.model.BotChannelKey;
import com.nnm.bot.core.channel.model.BotChannelSnapshot;
import com.nnm.bot.core.channel.topology.BotTopologyStore;
import com.nnm.bot.core.channel.model.BotChannelInstanceMetadata;
import com.nnm.bot.core.channel.registry.BotChannelRegistry;
import com.nnm.bot.core.channel.runtime.ClusterBotRuntime;
import com.nnm.bot.core.channel.constant.BotChannelStatus;
import jakarta.annotation.Resource;
import java.time.Instant;
import java.util.List;
import java.util.Comparator;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;

/** 合并本机连接注册表与集群共享渠道状态。 */
@Service
public class BotChannelStatusServiceImpl implements BotChannelStatusService {
    @Resource
    private BotChannelRegistry botChannelRegistry;
    @Resource
    private ObjectProvider<ClusterBotRuntime> clusterBotRuntimeProvider;
    @Resource
    private BotTopologyStore botTopologyStore;
    private final Map<String, FallbackStatus> fallbackStatuses = new ConcurrentHashMap<>();

    /**
     * 判断{@code Distributed}是否成立。
     *
     * @return {@code Distributed}是否成立
     */
    @Override
    public boolean isDistributed() {
        return clusterBotRuntimeProvider.getIfAvailable() != null;
    }

    /**
     * 返回符合当前条件的快照集合。
     *
     * @return 匹配到的机器人渠道快照列表
     */
    @Override
    public List<BotChannelSnapshot> snapshots() {
        List<BotChannelInstanceMetadata> instances = botTopologyStore.snapshot().metadata().values().stream()
            .sorted(Comparator.comparing(BotChannelInstanceMetadata::instanceId)).toList();
        Set<String> instanceIds =
            instances.stream().map(BotChannelInstanceMetadata::instanceId).collect(Collectors.toSet());
        fallbackStatuses.keySet().removeIf(instanceId -> !instanceIds.contains(instanceId));

        ClusterBotRuntime cluster = clusterBotRuntimeProvider.getIfAvailable();
        State state = cluster == null ? null : cluster.states(instances);
        Map<String, String> desiredStates = state == null ? Map.of() : state.desiredStates();
        Map<BotChannelKey, BotChannelSnapshot> shared = state == null ? Map.of() : state.snapshots();
        Map<String, BotChannelSnapshot> failures = state == null ? Map.of() : state.startFailures();
        return instances.stream().map(instance -> {
            BotChannelKey key = new BotChannelKey(instance.platform(), instance.botAccountId());
            if (!instance.enabled())
                return fallback(instance, key, BotChannelStatus.DISABLED, null);
            BotChannelSnapshot botChannelSnapshot =
                cluster == null ? botChannelRegistry.find(key).orElse(null) : shared.get(key);
            // 停止意图高于残留失败；健康状态仍以有效租约对应的运行快照为准。
            if ("false".equals(desiredStates.get(instance.instanceId()))) {
                return fallback(instance, key, botChannelSnapshot != null && isActive(botChannelSnapshot.status())
                    ? BotChannelStatus.STOPPING : BotChannelStatus.STOPPED, null);
            }
            if (botChannelSnapshot != null) {
                fallbackStatuses.remove(instance.instanceId());
                return botChannelSnapshot;
            }
            BotChannelSnapshot failureSnapshot = failures.get(instance.instanceId());
            if (failureSnapshot != null && "true".equals(desiredStates.get(instance.instanceId())))
                return failureSnapshot;
            if ("true".equals(desiredStates.get(instance.instanceId()))) {
                // 有效共享快照优先于本节点协调错误，避免其他节点正常连接时误报失败。
                String failure = cluster == null ? null : cluster.reconciliationFailure().orElse(null);
                return fallback(instance, key, failure == null ? BotChannelStatus.CONNECTING : BotChannelStatus.ERROR,
                    failure);
            }
            return fallback(instance, key, BotChannelStatus.STOPPED, null);
        }).toList();
    }

    /**
     * 返回降级结果。
     *
     * @param instance 实例
     * @param key 目标机器人渠道状态的键
     * @param status 状态
     * @param lastError 末尾错误
     * @return 机器人渠道快照
     */
    private BotChannelSnapshot fallback(BotChannelInstanceMetadata instance, BotChannelKey key, BotChannelStatus status,
        String lastError) {
        FallbackStatus fallback = fallbackStatuses.compute(instance.instanceId(),
            (ignored,
                previous) -> previous != null && previous.status() == status
                    && Objects.equals(previous.lastError(), lastError) ? previous
                        : new FallbackStatus(status, Instant.now(), lastError));
        return new BotChannelSnapshot(instance.instanceId(), key, instance.platform().capabilities(), fallback.status(),
            fallback.statusChangedAt(), fallback.lastError());
    }

    /**
     * 判断有效是否成立。
     *
     * @param status 状态
     * @return 有效是否成立
     */
    private boolean isActive(BotChannelStatus status) {
        return status != BotChannelStatus.DISABLED && status != BotChannelStatus.STOPPED
            && status != BotChannelStatus.START_FAILED && status != BotChannelStatus.STOPPING;
    }

    private record FallbackStatus(BotChannelStatus status, Instant statusChangedAt, String lastError) {
    }
}
