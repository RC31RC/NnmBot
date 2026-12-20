package com.nnm.bot.core.channel.runtime;

import com.nnm.bot.core.channel.model.BotChannelKey;
import com.nnm.bot.core.channel.constant.BotChannelStatus;
import com.nnm.bot.core.channel.model.BotChannelInstanceMetadata;
import com.nnm.bot.core.channel.model.BotChannelSnapshot;
import com.nnm.bot.core.channel.runtime.ClusterBotRuntime.SharedStatus;
import com.nnm.bot.core.config.ClusterProperties;
import io.github.rdt.state.SharedStateStore;
import io.github.rdt.redisson.lease.RedisOwnerLeaseService;
import io.github.rdt.redisson.lease.RedisOwnerLeaseService.Lease;
import io.github.rdt.support.KeySpace;
import jakarta.annotation.Resource;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Stream;
import org.redisson.api.RedissonClient;
import org.redisson.client.codec.StringCodec;
import org.springframework.stereotype.Component;

/** Redis 运行状态的统一入口；展示快照可批量读取，发送授权仍实时校验租约。 */
@Component
public class BotRuntimeStateStore {
    @Resource
    private SharedStateStore sharedStateStore;
    @Resource
    private RedisOwnerLeaseService redisOwnerLeaseService;
    /** 存储各实例的机器人运行期望状态。 */
    @Resource(name = "rdtRuntimeRedis")
    private RedissonClient runtimeRedisClient;
    @Resource
    private KeySpace keySpace;
    @Resource
    private ClusterProperties clusterProperties;

    /**
     * request机器人运行时状态存储。
     *
     * @param instanceId 实例标识
     * @param running 运行中
     */
    public void request(String instanceId, boolean running) {
        clearStartFailure(instanceId);
        runtimeRedisClient.<String, String>getMap(keySpace.key("bot", "desired"), StringCodec.INSTANCE).put(instanceId,
            Boolean.toString(running));
    }

    /**
     * 返回预期{@code States}。
     *
     * @return 按键组织的字符串映射
     */
    public Map<String, String> desiredStates() {
        return Map.copyOf(runtimeRedisClient
            .<String, String>getMap(keySpace.key("bot", "desired"), StringCodec.INSTANCE).readAllMap());
    }

    /**
     * 发布机器人运行时状态存储。
     *
     * @param statuses {@code statuses}
     */
    public void publish(Map<BotChannelKey, SharedStatus> statuses) {
        Map<String, SharedStatus> values = new HashMap<>();
        statuses.forEach((key, status) -> values.put(statusKey(key), status));
        if (!values.isEmpty())
            sharedStateStore.putAll(values, clusterProperties.ownerLease());
    }

    /**
     * 读取机器人运行时状态存储。
     *
     * @param instances 实例集合
     * @return 状态
     */
    public State read(List<BotChannelInstanceMetadata> instances) {
        Map<BotChannelKey, String> requested = new HashMap<>();
        instances.forEach(instance -> requested.put(new BotChannelKey(instance.platform(), instance.botAccountId()),
            instance.instanceId()));
        return read(requested, desiredStates());
    }

    /**
     * 读取机器人运行时状态存储。
     *
     * @param requested 请求的
     * @param desired 预期
     * @return 状态
     */
    private State read(Map<BotChannelKey, String> requested, Map<String, String> desired) {
        if (requested.isEmpty())
            return new State(desired, Map.of(), Map.of(), Map.of());
        Map<String, SharedStatus> statuses = sharedStateStore
            .getAll(requested.keySet().stream().map(this::statusKey).toList(), ClusterBotRuntime.SharedStatus.class);
        List<String> ids = requested.values().stream().filter(id -> id != null).toList();
        Map<String, StartFailure> errors = ids.isEmpty() ? Map.of()
            : sharedStateStore.getAll(ids.stream().map(this::failureKey).toList(), StartFailure.class);
        List<Lease> expected = Stream.concat(statuses.values().stream().flatMap(entry -> {
            SharedStatus status = entry;
            return status == null ? Stream.empty() : Stream.of(status.lease(), status.affinity());
        }), errors.values().stream().flatMap(entry -> {
            StartFailure failure = entry;
            return failure == null ? Stream.empty() : Stream.of(failure.lease(), failure.affinity());
        })).filter(lease -> lease != null).toList();
        // 同一轮状态展示共用一批租约代次，避免逐实例查询以及旧 owner 的错误覆盖接管后的连接。
        Map<String, Lease> current = expected.isEmpty() ? Map.of()
            : redisOwnerLeaseService.findAll(expected.stream().map(Lease::name).distinct().toList());
        Map<BotChannelKey, BotChannelSnapshot> snapshots = new HashMap<>();
        Map<String, BotChannelSnapshot> failures = new HashMap<>();
        Map<BotChannelKey, String> connectedOwners = new HashMap<>();
        requested.forEach((key, id) -> {
            SharedStatus status = statuses.get(statusKey(key));
            if (status != null && valid(status.lease(), status.affinity(), current)) {
                snapshots.put(key, status.snapshot());
                if (status.snapshot().status() == BotChannelStatus.CONNECTED)
                    connectedOwners.put(key, status.lease().owner());
            }
            StartFailure failure = id == null ? null : errors.get(failureKey(id));
            if (failure != null && validFailure(failure, current))
                failures.put(id, failure.snapshot());
        });
        return new State(desired, snapshots, failures, connectedOwners);
    }

    /**
     * 返回快照集合。
     *
     * @param requested 请求的
     * @return 渠道快照和同一租约代次的在线节点
     */
    public State channels(Collection<BotChannelKey> requested) {
        Map<BotChannelKey, String> keys = new HashMap<>();
        requested.forEach(key -> keys.put(key, null));
        return read(keys, Map.of());
    }

    /**
     * 启动{@code Failed}。
     *
     * @param id 当前业务对象的唯一标识
     * @param lease 租约
     * @param affinity 亲和性
     * @param botChannelSnapshot 机器人渠道快照
     */
    public void startFailed(String id, Lease lease, Lease affinity, BotChannelSnapshot botChannelSnapshot) {
        sharedStateStore.put(failureKey(id), new StartFailure(lease, affinity, botChannelSnapshot),
            clusterProperties.taskRetention());
    }

    /**
     * 清除启动失败记录。
     *
     * @param id 当前业务对象的唯一标识
     */
    public void clearStartFailure(String id) {
        sharedStateStore.evict(failureKey(id));
    }

    /**
     * 启动失败。
     *
     * @param id 当前业务对象的唯一标识
     * @return 匹配到的结果，找不到时为空
     */
    public Optional<BotChannelSnapshot> startFailure(String id) {
        return Optional.ofNullable(startFailures(List.of(id)).get(id));
    }

    /**
     * 读取仍有效的实例启动失败记录。
     *
     * @param ids 标识集合
     * @return 当前可以查询的启动失败记录
     */
    public Map<String, BotChannelSnapshot> startFailures(Collection<String> ids) {
        if (ids.isEmpty())
            return Map.of();
        Map<String, StartFailure> values =
            sharedStateStore.getAll(ids.stream().map(this::failureKey).toList(), StartFailure.class);
        List<Lease> expected = values.values().stream().filter(failure -> failure != null)
            .flatMap(failure -> Stream.of(failure.lease(), failure.affinity())).filter(lease -> lease != null).toList();
        Map<String, Lease> current = expected.isEmpty() ? Map.of()
            : redisOwnerLeaseService.findAll(expected.stream().map(Lease::name).distinct().toList());
        Map<String, BotChannelSnapshot> failures = new HashMap<>();
        ids.forEach(id -> {
            StartFailure failure = values.get(failureKey(id));
            if (failure != null && validFailure(failure, current))
                failures.put(id, failure.snapshot());
        });
        return Map.copyOf(failures);
    }

    /**
     * 判断失败是否满足约束。
     *
     * @param failure 触发本次处理的异常或失败原因
     * @param current 当前
     * @return 失败是否满足约束
     */
    private boolean validFailure(StartFailure failure, Map<String, Lease> current) {
        if (failure.lease() == null)
            return false;
        Lease owner = current.get(failure.lease().name());
        Lease affinity = failure.affinity() == null ? null : current.get(failure.affinity().name());
        // 启动失败后租约会释放，仍保留失败原因；一旦出现其他代次的 owner 就不再采用旧错误。
        return (owner == null || owner.equals(failure.lease()))
            && (affinity == null || affinity.equals(failure.affinity()));
    }

    /**
     * 判断机器人运行时状态存储是否满足约束。
     *
     * @param lease 租约
     * @param affinity 亲和性
     * @param current 当前
     * @return 机器人运行时状态存储是否满足约束
     */
    private boolean valid(Lease lease, Lease affinity, Map<String, Lease> current) {
        return lease != null && lease.equals(current.get(lease.name()))
            && (affinity == null || affinity.equals(current.get(affinity.name())));
    }

    public record StartFailure(Lease lease, Lease affinity, BotChannelSnapshot snapshot) {
    }

    public record State(Map<String, String> desiredStates, Map<BotChannelKey, BotChannelSnapshot> snapshots,
        Map<String, BotChannelSnapshot> startFailures, Map<BotChannelKey, String> connectedOwners) {
        /**
         * 初始化机器人运行时状态存储状态持有的状态与依赖。
         *
         * @param desiredStates 预期{@code States}
         * @param connectedOwners 通过当前租约校验的在线节点
         * @param snapshots 快照集合
         * @param startFailures 起点失败记录
         */
        public State {
            desiredStates = Map.copyOf(desiredStates);
            snapshots = Map.copyOf(snapshots);
            startFailures = Map.copyOf(startFailures);
            connectedOwners = Map.copyOf(connectedOwners);
        }
    }

    /**
     * 返回状态键。
     *
     * @param key 用于检索或存储的键
     * @return 对应的状态键
     */
    private String statusKey(BotChannelKey key) {
        return "bot-status:" + key.platform() + ":" + key.botAccountId();
    }

    /**
     * 返回失败键。
     *
     * @param id 当前业务对象的唯一标识
     * @return 对应的失败键
     */
    private String failureKey(String id) {
        return "bot-start-failure-v2:" + id;
    }
}
