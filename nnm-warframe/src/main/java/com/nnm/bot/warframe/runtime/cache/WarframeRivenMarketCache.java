package com.nnm.bot.warframe.runtime.cache;

import io.github.rdt.state.SharedStateStore;
import io.github.rdt.support.KeySpace;
import jakarta.annotation.Resource;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.function.Supplier;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.springframework.stereotype.Component;

/** 共享短期市场结果。同键只由一个实例采样，等待者使用已有缓存。 */
@Component
public class WarframeRivenMarketCache {
    /** 复用集群 Redis 的有过期时间序列化。 */
    @Resource
    private SharedStateStore store;
    @Resource
    private KeySpace keys;
    @Resource(name = "rdtRuntimeRedis")
    private RedissonClient redis;

    /**
     * 读取或认领结果键对应的一次采样。
     *
     * @param name 业务键
     * @param type 值类型
     * @param ttl 根据结果计算的保留时长
     * @param load 采样逻辑
     * @param <T> 业务类型
     * @return 当前可用结果，另一实例正在首次采集时为空
     */
    public <T> Optional<T> get(String name, Class<T> type, Function<T, Duration> ttl, Supplier<T> load) {
        String key = key(name);
        Optional<T> value = store.get(key, type);
        if (value.isPresent())
            return value;
        RLock lease = redis.getLock(keys.key("warframe-riven-market-lock", name));
        if (!lease.tryLock())
            return store.get(key, type);
        try {
            value = store.get(key, type);
            if (value.isPresent())
                return value;
            T result = load.get();
            store.put(key, result, ttl.apply(result));
            return Optional.of(result);
        } finally {
            lease.unlock();
        }
    }

    /**
     * 批量读取历史快照，保留每个结果对应的业务键。
     *
     * @param names 业务键
     * @param type 值类型
     * @param <T> 业务类型
     * @return 存在的快照
     */
    public <T> Map<String, T> history(List<String> names, Class<T> type) {
        return store.getAll(names.stream().map(this::key).toList(), type);
    }

    /** @param name 业务键；@return Redis 共享状态键。 */
    public String key(String name) {
        return keys.key("warframe-riven-market", name);
    }
}
