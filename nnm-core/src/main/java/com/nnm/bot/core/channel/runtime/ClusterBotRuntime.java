package com.nnm.bot.core.channel.runtime;

import static com.nnm.bot.core.channel.constant.BotChannelStatus.CONNECTED;
import cn.hutool.core.text.CharSequenceUtil;
import com.nnm.bot.core.channel.model.BotChannelInstanceMetadata;
import com.nnm.bot.core.channel.model.BotChannelInstanceRecord;
import com.nnm.bot.core.channel.model.BotChannelKey;
import com.nnm.bot.core.channel.model.BotChannelSnapshot;
import com.nnm.bot.core.channel.registry.BotChannelRegistry;
import com.nnm.bot.core.channel.topology.BotTopologySnapshot;
import com.nnm.bot.core.channel.topology.BotTopologyStore;
import com.nnm.bot.core.config.ClusterProperties;
import io.github.rdt.redisson.lease.RedisOwnerLeaseService.Lease;
import io.github.rdt.redisson.lease.RedisOwnerLeaseService;
import io.github.rdt.runtime.RuntimeIdentity;
import io.github.rdt.spring.lease.NodeIdentityLease;
import io.github.rdt.spring.lease.NodeIdentityListener;
import jakarta.annotation.PreDestroy;
import jakarta.annotation.Resource;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map.Entry;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.BooleanSupplier;
import java.util.function.LongSupplier;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/** 期望状态由集群共享，只有租约所有者建立连接，各节点独立校准本地状态。 */
@Slf4j
@Component
public class ClusterBotRuntime implements NodeIdentityListener {
    private final ReentrantLock reconciliationLock = new ReentrantLock();

    @Resource
    private RedisOwnerLeaseService redisOwnerLeaseService;
    @Resource
    private NodeIdentityLease nodeIdentityLease;
    @Resource
    private ClusterProperties clusterProperties;
    @Resource
    private RuntimeIdentity runtimeIdentity;
    @Resource
    private BotChannelRegistry botChannelRegistry;
    @Resource
    private ObjectProvider<BotChannelRuntimeManager> botChannelRuntimeManagerProvider;
    @Resource
    private ObjectProvider<BotConnectionPlacementCoordinator> botConnectionPlacementCoordinatorProvider;
    @Resource
    private BotRuntimeStateStore botRuntimeStateStore;

    @Resource
    private BotTopologyStore botTopologyStore;

    private final Map<String, OwnedConnection> owned = new HashMap<>();
    private final Map<String, Lease> affinities = new HashMap<>();
    // 这些值只用于本 JVM 的等待与重试；使用单调时间，避免系统校时改变退避时长。
    private LongSupplier monotonicNanos = System::nanoTime;
    private final Map<String, Long> componentStartedAt = new HashMap<>();
    private final Map<String, Long> componentUnhealthySince = new HashMap<>();
    private final Map<String, Long> componentBackoffUntil = new HashMap<>();
    private final Map<String, Long> startRetryUntil = new HashMap<>();
    private final Map<String, PlacementConflict> placementConflicts = new HashMap<>();
    private volatile ReconciliationFailure reconciliationFailure;
    private boolean stopped;

    /**
     * request集群机器人运行时。
     *
     * @param instanceId 实例标识
     * @param running 运行中
     */
    public void request(String instanceId, boolean running) {
        Runnable write = () -> botRuntimeStateStore.request(instanceId, running);
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                /** 在当前数据库事务提交成功后执行已登记的操作。 */
                @Override
                public void afterCommit() {
                    write.run();
                }
            });
        } else {
            write.run();
        }
    }

    /**
     * 返回预期{@code States}。
     *
     * @return 按键组织的字符串映射
     */
    public Map<String, String> desiredStates() {
        return botRuntimeStateStore.desiredStates();
    }

    /** 根据共享期望状态和当前租约调整本节点持有的机器人连接。 */
    public void reconcile() {
        reconciliationLock.lock();
        try {
            if (stopped)
                return;
            try {
                if (!nodeIdentityLease.isHealthy()) {
                    identityLost();
                    ReconciliationFailure failure =
                        new ReconciliationFailure("node-identity", "节点身份租约暂不可用，正在自动恢复，请稍后重试");
                    if (!failure.equals(reconciliationFailure))
                        log.warn(failure.message());
                    reconciliationFailure = failure;
                    return;
                }
                renewAffinities();
                renewOwnedConnections();

                Map<String, String> desired = botRuntimeStateStore.desiredStates();
                // 本轮协调只持有一个版本，不能把旧实例配置与刷新后的连接分组混用。
                BotTopologySnapshot topologySnapshot = botTopologyStore.snapshot();
                List<BotChannelInstanceRecord> records = List.copyOf(topologySnapshot.instances().values());
                Map<String, String> placement = topologySnapshot.connectionGroups();
                Map<String, BotChannelInstanceRecord> eligible = new HashMap<>();
                records.stream().filter(BotChannelInstanceRecord::enabled)
                    .filter(record -> "true".equals(desired.get(record.instanceId())))
                    .forEach(record -> eligible.put(record.instanceId(), record));

                startRetryUntil.keySet().retainAll(eligible.keySet());
                stopRemovedOrDisabled(eligible);
                Map<String, String> targets = placementTargets(records, placement);
                reconcilePlacement(placement, targets);
                reconcileComponentHealth(eligible, placement);
                startEligible(eligible, placement, targets);
                publishStatuses();
                releaseUnusedAffinities();
                if (reconciliationFailure != null) {
                    reconciliationFailure = null;
                    log.info("Bot cluster reconciliation recovered");
                }
            } catch (RuntimeException exception) {
                reconciliationFailure = new ReconciliationFailure(exception.getClass().getName(),
                    exception.getMessage() == null ? exception.getClass().getSimpleName() : exception.getMessage());
                try {
                    identityLost();
                } catch (RuntimeException cleanupFailure) {
                    if (cleanupFailure != exception)
                        exception.addSuppressed(cleanupFailure);
                }
                throw exception;
            }
        } finally {
            reconciliationLock.unlock();
        }
    }

    /** 单租约直接续期。多租约独立核对令牌，任一通信异常交给协调入口整体撤销。 */
    private Set<Lease> renewLeases(List<Lease> current) {
        if (current.isEmpty())
            return Set.of();
        if (current.size() == 1) {
            Lease lease = current.getFirst();
            return redisOwnerLeaseService.renew(lease, clusterProperties.ownerLease()) ? Set.of(lease) : Set.of();
        }
        return redisOwnerLeaseService.renewAll(current, clusterProperties.ownerLease());
    }

    /** 先处理亲和租约丢失，再从仍存活的连接构造账号续期批次。 */
    private void renewAffinities() {
        Set<Lease> renewed = renewLeases(List.copyOf(affinities.values()));
        for (Entry<String, Lease> entry : List.copyOf(affinities.entrySet())) {
            if (!renewed.contains(entry.getValue())) {
                stopComponent(entry.getKey());
                affinities.remove(entry.getKey());
                componentUnhealthySince.remove(entry.getKey());
                componentStartedAt.remove(entry.getKey());
            }
        }
    }

    /** 续期归当前方持有{@code Connections}。 */
    private void renewOwnedConnections() {
        Set<Lease> renewed = renewLeases(owned.values().stream().map(OwnedConnection::lease).toList());
        for (Entry<String, OwnedConnection> entry : List.copyOf(owned.entrySet())) {
            if (!renewed.contains(entry.getValue().lease())) {
                stopLocal(entry.getKey());
            }
        }
    }

    /**
     * 停止{@code Removed}或停用。
     *
     * @param eligible 符合条件
     */
    private void stopRemovedOrDisabled(Map<String, BotChannelInstanceRecord> eligible) {
        for (Entry<String, OwnedConnection> entry : List.copyOf(owned.entrySet())) {
            BotChannelInstanceRecord expected = eligible.get(entry.getKey());
            if (!entry.getValue().active || expected == null || !entry.getValue().record().equals(expected)) {
                stopLocal(entry.getKey());
            }
        }
    }

    /**
     * 返回放置目标。
     *
     * @param records 记录集合
     * @param placement 放置
     * @return 按键组织的字符串映射
     */
    private Map<String, String> placementTargets(List<BotChannelInstanceRecord> records,
        Map<String, String> placement) {
        Map<String, String> targets = new HashMap<>();
        BotConnectionPlacementCoordinator coordinator = botConnectionPlacementCoordinatorProvider == null ? null
            : botConnectionPlacementCoordinatorProvider.getIfAvailable();
        Map<String, Lease> currentOwners =
            redisOwnerLeaseService.findAll(records.stream().map(record -> leaseName(key(record))).toList());
        for (String component : new HashSet<>(placement.values())) {
            List<String> members = BotConnectionPlacementCoordinator.members(component, placement);
            Optional<String> approved =
                coordinator == null ? Optional.empty() : coordinator.approvedTarget(component, members);
            if (approved.isPresent()) {
                targets.put(component, approved.get());
                continue;
            }
            Set<String> owners = new HashSet<>();
            records.stream().filter(record -> members.contains(record.instanceId()))
                .map(record -> currentOwners.get(leaseName(key(record)))).filter(Objects::nonNull)
                .forEach(lease -> owners.add(lease.owner()));
            if (!owners.isEmpty())
                targets.put(component, owners.size() == 1 ? owners.iterator().next() : "");
        }
        return targets;
    }

    /**
     * 核对并调整放置。
     *
     * @param placement 放置
     * @param targets 目标
     */
    private void reconcilePlacement(Map<String, String> placement, Map<String, String> targets) {
        Set<String> conflicts = new HashSet<>();
        for (OwnedConnection connection : List.copyOf(owned.values())) {
            String id = connection.record().instanceId();
            String expected = placement.get(id);
            String target = targets.get(expected);
            if (CharSequenceUtil.isNotEmpty(target) && !runtimeIdentity.instanceId().equals(target)) {
                // 两个节点都存活时，只有已批准的转移才能变更所有者。
                stopLocal(id);
                continue;
            }
            if (Objects.equals(expected, connection.affinityName()))
                continue;
            if ("".equals(target)) {
                conflicts.add(id);
                PlacementConflict conflict = new PlacementConflict(connection.affinityName(), expected);
                if (!conflict.equals(placementConflicts.put(id, conflict))) {
                    log.warn("Bot placement requires administrator confirmation: instance={}, component={}", id,
                        expected);
                }
                continue;
            }
            Lease affinity = expected == null ? null : acquireAffinity(expected);
            if (expected != null && affinity == null)
                continue;
            // 一次 volatile 替换保留现有连接及守卫，账号认领保持不变。
            connection.placement = new ConnectionPlacement(expected, affinity);
        }
        placementConflicts.keySet().retainAll(conflicts);
    }

    /**
     * 返回获取亲和性。
     *
     * @param name 用于查找或展示的名称
     * @return 租约
     */
    private Lease acquireAffinity(String name) {
        Lease current = affinities.get(name);
        if (current != null)
            return current;
        Optional<Lease> acquired = redisOwnerLeaseService.acquire("bot-affinity:" + name, runtimeIdentity.instanceId(),
            clusterProperties.ownerLease());
        acquired.ifPresent(lease -> {
            affinities.put(name, lease);
            componentStartedAt.putIfAbsent(name, monotonicNanos.getAsLong());
        });
        return acquired.orElse(null);
    }

    /**
     * 依据组件所属实例及连接状态执行接管或故障退让。
     *
     * @param eligible 符合条件
     * @param placement 放置
     */
    private void reconcileComponentHealth(Map<String, BotChannelInstanceRecord> eligible,
        Map<String, String> placement) {
        long now = monotonicNanos.getAsLong();
        Map<String, List<OwnedConnection>> localComponents = owned.values().stream().collect(Collectors
            .groupingBy(connection -> componentName(connection.record(), placement, connection.affinityName())));
        for (Entry<String, List<OwnedConnection>> entry : localComponents.entrySet()) {
            String component = entry.getKey();
            List<BotChannelInstanceRecord> expected = eligible.values().stream()
                .filter(
                    record -> component.equals(componentName(record, placement, placement.get(record.instanceId()))))
                .toList();
            // 不能仅因数据库拓扑变化，就把旧拓扑中的健康所有者
            // 强行迁入新连通分量；该变更由显式停止流程处理。
            if (expected.size() != entry.getValue().size()) {
                continue;
            }
            boolean healthy = entry.getValue().stream().anyMatch(connection -> isConnected(connection.record()));
            if (healthy) {
                componentUnhealthySince.remove(component);
                continue;
            }
            long started = componentStartedAt.computeIfAbsent(component, ignored -> now);
            if (now - started < clusterProperties.componentStartupGrace().toNanos()) {
                continue;
            }
            long unhealthySince = componentUnhealthySince.computeIfAbsent(component, ignored -> now);
            if (now - unhealthySince < clusterProperties.componentFailureThreshold().toNanos()) {
                continue;
            }
            log.warn(
                "All connections in component {} have been unavailable for {} ms; " + "releasing the whole component",
                component, TimeUnit.NANOSECONDS.toMillis(now - unhealthySince));
            stopComponent(component);
            BotConnectionPlacementCoordinator coordinator = botConnectionPlacementCoordinatorProvider == null ? null
                : botConnectionPlacementCoordinatorProvider.getIfAvailable();
            if (coordinator != null)
                coordinator.clearApproval(component);
            componentBackoffUntil.put(component, now + clusterProperties.componentFailoverBackoff().toNanos());
            componentUnhealthySince.remove(component);
            componentStartedAt.remove(component);
        }
    }

    /**
     * 启动符合条件。
     *
     * @param eligible 符合条件
     * @param placement 放置
     * @param targets 目标
     */
    private void startEligible(Map<String, BotChannelInstanceRecord> eligible, Map<String, String> placement,
        Map<String, String> targets) {
        long now = monotonicNanos.getAsLong();
        for (BotChannelInstanceRecord record : eligible.values().stream()
            .sorted(Comparator.comparing(BotChannelInstanceRecord::instanceId)).toList()) {
            Long retryAt = startRetryUntil.get(record.instanceId());
            if (owned.containsKey(record.instanceId())) {
                if (retryAt != null && now - retryAt >= 0) {
                    retryStart(record, now);
                }
                continue;
            }
            if (retryAt != null && now - retryAt < 0) {
                continue;
            }
            String affinityName = placement.get(record.instanceId());
            Long backoffUntil = componentBackoffUntil.get(affinityName);
            if (backoffUntil != null && now - backoffUntil < 0) {
                continue;
            }
            String target = targets.get(affinityName);
            if (target != null && !runtimeIdentity.instanceId().equals(target))
                continue;
            Lease affinity = affinityName == null ? null : acquireAffinity(affinityName);
            if (affinityName != null && affinity == null)
                continue;
            Optional<Lease> lease = redisOwnerLeaseService.acquire(leaseName(key(record)), runtimeIdentity.instanceId(),
                clusterProperties.ownerLease());
            if (lease.isEmpty())
                continue;
            OwnedConnection connection = new OwnedConnection(record, lease.get(), affinityName, affinity);
            owned.put(record.instanceId(), connection);
            retryStart(record, now);
        }
    }

    /**
     * 处理重试起点相关状态。
     *
     * @param record 记录
     * @param now 当前时刻
     */
    private void retryStart(BotChannelInstanceRecord record, long now) {
        try {
            botChannelRuntimeManagerProvider.getObject().startLocal(record.instanceId(), key(record));
            botRuntimeStateStore.clearStartFailure(record.instanceId());
            startRetryUntil.remove(record.instanceId());
            if (placementName(record) != null) {
                componentStartedAt.putIfAbsent(placementName(record), now);
            }
        } catch (RuntimeException exception) {
            OwnedConnection connection = owned.get(record.instanceId());
            if (connection != null)
                botChannelRegistry.find(key(record)).ifPresent(snapshot -> botRuntimeStateStore
                    .startFailed(record.instanceId(), connection.lease(), connection.affinity(), snapshot));
            startRetryUntil.put(record.instanceId(), now + clusterProperties.componentFailoverBackoff().toNanos());
            throw exception;
        }
    }

    /**
     * 返回放置名称。
     *
     * @param record 记录
     * @return 放置名称文本
     */
    private String placementName(BotChannelInstanceRecord record) {
        OwnedConnection connection = owned.get(record.instanceId());
        return connection == null ? null : connection.affinityName();
    }

    /** 发布{@code Statuses}。 */
    private void publishStatuses() {
        Map<BotChannelKey, SharedStatus> statuses = new HashMap<>();
        owned.values()
            .forEach(connection -> botChannelRegistry.find(key(connection.record())).ifPresent(snapshot -> statuses
                .put(key(connection.record()), new SharedStatus(connection.lease(), connection.affinity(), snapshot))));
        botRuntimeStateStore.publish(statuses);
    }

    /**
     * 判断{@code Connected}是否成立。
     *
     * @param record 记录
     * @return {@code Connected}是否成立
     */
    private boolean isConnected(BotChannelInstanceRecord record) {
        return botChannelRegistry.find(key(record)).map(snapshot -> snapshot.status() == CONNECTED).orElse(false);
    }

    /**
     * 返回组件名称。
     *
     * @param record 记录
     * @param placement 放置
     * @param fallback 降级结果
     * @return 组件名称文本
     */
    private String componentName(BotChannelInstanceRecord record, Map<String, String> placement, String fallback) {
        return placement.getOrDefault(record.instanceId(), fallback == null ? record.instanceId() : fallback);
    }

    /**
     * 返回保护器。
     *
     * @param key 用于检索或存储的键
     * @return 布尔供应函数
     */
    public BooleanSupplier guard(BotChannelKey key) {
        reconciliationLock.lock();
        try {
            OwnedConnection connection =
                owned.values().stream().filter(value -> key(value.record()).equals(key)).findFirst().orElse(null);
            Predicate<List<Lease>> ownership = nodeIdentityLease.ownershipGuard();
            return () -> {
                if (connection == null || !connection.active)
                    return false;
                // 每次发送重新取得亲和组并联查全部令牌。等待期间失去连接或更换归属时，旧结果不得放行。
                ConnectionPlacement placement = connection.placement;
                List<Lease> required = placement.lease() == null ? List.of(connection.lease())
                    : List.of(connection.lease(), placement.lease());
                return ownership.test(required) && connection.active && connection.placement == placement;
            };
        } finally {
            reconciliationLock.unlock();
        }
    }

    /**
     * 返回快照。
     *
     * @param key 用于检索或存储的键
     * @return 匹配到的结果，找不到时为空
     */
    public Optional<BotChannelSnapshot> snapshot(BotChannelKey key) {
        return Optional.ofNullable(botRuntimeStateStore.channels(List.of(key)).snapshots().get(key));
    }

    /**
     * 返回{@code states}。
     *
     * @param instances 实例集合
     * @return 状态
     */
    public BotRuntimeStateStore.State states(List<BotChannelInstanceMetadata> instances) {
        return botRuntimeStateStore.read(instances);
    }

    /**
     * 返回快照集合。
     *
     * @param keys 键集合
     * @return 按键组织的机器人渠道快照映射
     */
    public Map<BotChannelKey, BotChannelSnapshot> snapshots(List<BotChannelKey> keys) {
        return botRuntimeStateStore.channels(keys).snapshots();
    }

    /** 批量解析持有有效连接租约的 RDT 节点，用于把请求路由至唯一执行者。 */
    public Map<BotChannelKey, String> connectedOwners(List<BotChannelKey> keys) {
        return botRuntimeStateStore.channels(keys).connectedOwners();
    }

    /**
     * 提供当前可以查询的启动失败记录。
     *
     * @param ids 标识集合
     * @return 当前可以查询的启动失败记录
     */
    public Map<String, BotChannelSnapshot> startFailures(List<String> ids) {
        return botRuntimeStateStore.startFailures(ids);
    }

    /**
     * 返回{@code reconciliation}失败。
     *
     * @return 匹配到的结果，找不到时为空
     */
    public Optional<String> reconciliationFailure() {
        ReconciliationFailure failure = reconciliationFailure;
        return failure == null ? Optional.empty() : Optional.of(failure.message());
    }

    /**
     * 启动失败。
     *
     * @param instanceId 实例标识
     * @return 匹配到的结果，找不到时为空
     */
    public Optional<BotChannelSnapshot> startFailure(String instanceId) {
        return botRuntimeStateStore.startFailure(instanceId);
    }

    /**
     * 判断本地所有者是否成立。
     *
     * @param key 用于检索或存储的键
     * @return 本地所有者是否成立
     */
    public boolean isLocalOwner(BotChannelKey key) {
        return guard(key).getAsBoolean();
    }

    /**
     * 停止组件。
     *
     * @param component 组件
     */
    private void stopComponent(String component) {
        for (OwnedConnection connection : List.copyOf(owned.values())) {
            String current =
                connection.affinityName() == null ? connection.record().instanceId() : connection.affinityName();
            if (component.equals(current)) {
                stopLocal(connection.record().instanceId());
            }
        }
    }

    /**
     * 停止本地。
     *
     * @param id 当前业务对象的唯一标识
     */
    private void stopLocal(String id) {
        placementConflicts.remove(id);
        OwnedConnection connection = owned.get(id);
        if (connection != null)
            connection.active = false;
        botChannelRuntimeManagerProvider.getObject().removeRuntime(id);
        if (connection != null)
            redisOwnerLeaseService.release(connection.lease());
        owned.remove(id);
    }

    /** 节点身份租约失效时停用本节点持有的连接。 */
    @Override
    public void identityLost() {
        reconciliationLock.lock();
        try {
            // 先撤销所有回调；单个连接器清理失败也不能保留其他有效回调。
            owned.values().forEach(connection -> connection.active = false);
            for (String id : List.copyOf(owned.keySet()))
                stopLocal(id);
            releaseUnusedAffinities();
            componentUnhealthySince.clear();
        } finally {
            reconciliationLock.unlock();
        }
    }

    /** 释放已经没有本地连接依赖的组件租约。 */
    private void releaseUnusedAffinities() {
        Set<String> activeComponents = new HashSet<>();
        owned.values().forEach(connection -> {
            if (connection.affinityName() != null) {
                activeComponents.add(connection.affinityName());
            }
        });
        for (Entry<String, Lease> entry : List.copyOf(affinities.entrySet())) {
            if (activeComponents.contains(entry.getKey()))
                continue;
            redisOwnerLeaseService.release(entry.getValue());
            affinities.remove(entry.getKey());
            componentStartedAt.remove(entry.getKey());
        }
    }

    /** 释放集群机器人运行时持有的资源。 */
    @PreDestroy
    public void close() {
        reconciliationLock.lock();
        try {
            stopped = true;
            identityLost();
        } finally {
            reconciliationLock.unlock();
        }
    }

    /**
     * 提供对象在相应命名空间下的键。
     *
     * @param record 记录
     * @return 对象在相应命名空间下的键
     */
    private static BotChannelKey key(BotChannelInstanceRecord record) {
        return new BotChannelKey(record.platform(), record.botAccountId());
    }

    /**
     * 返回租约名称。
     *
     * @param key 用于检索或存储的键
     * @return 租约名称文本
     */
    private static String leaseName(BotChannelKey key) {
        return "bot:" + key.platform() + ":" + key.botAccountId();
    }

    /**
     * 返回状态键。
     *
     * @param key 用于检索或存储的键
     * @return 对应的状态键
     */
    private static String statusKey(BotChannelKey key) {
        return "bot-status:" + key.platform() + ":" + key.botAccountId();
    }

    /**
     * 启动失败键。
     *
     * @param instanceId 实例标识
     * @return 对应的启动失败记录键
     */
    private static String startFailureKey(String instanceId) {
        return "bot-start-failure:" + instanceId;
    }

    private record PlacementConflict(String current, String expected) {
    }

    private record ReconciliationFailure(String type, String message) {
    }

    private record ConnectionPlacement(String name, Lease lease) {
    }

    private static final class OwnedConnection {
        private final BotChannelInstanceRecord record;
        private final Lease lease;
        private volatile ConnectionPlacement placement;
        private volatile boolean active = true;

        /**
         * 初始化归当前方持有连接持有的状态与依赖。
         *
         * @param record 记录
         * @param lease 租约
         * @param affinityName 亲和性名称
         * @param affinity 亲和性
         */
        private OwnedConnection(BotChannelInstanceRecord record, Lease lease, String affinityName, Lease affinity) {
            this.record = record;
            this.lease = lease;
            this.placement = new ConnectionPlacement(affinityName, affinity);
        }

        /**
         * 返回记录。
         *
         * @return 机器人渠道实例记录
         */
        private BotChannelInstanceRecord record() {
            return record;
        }

        /**
         * 返回租约。
         *
         * @return 租约
         */
        private Lease lease() {
            return lease;
        }

        /**
         * 返回亲和性名称。
         *
         * @return 亲和性名称文本
         */
        private String affinityName() {
            return placement.name();
        }

        /**
         * 返回亲和性。
         *
         * @return 租约
         */
        private Lease affinity() {
            return placement.lease();
        }
    }

    public record SharedStatus(Lease lease, Lease affinity, BotChannelSnapshot snapshot) {
    }
}
