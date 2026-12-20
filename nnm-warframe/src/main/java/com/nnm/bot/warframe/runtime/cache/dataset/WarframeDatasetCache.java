package com.nnm.bot.warframe.runtime.cache.dataset;

import org.springframework.core.task.TaskRejectedException;
import com.nnm.bot.common.error.SystemException;
import com.nnm.bot.warframe.constant.WarframeCacheErrorCode;
import com.nnm.bot.warframe.constant.WarframeDatasetCacheNames;
import com.nnm.bot.warframe.runtime.config.cache.WarframeCacheProperties;
import jakarta.annotation.Resource;
import java.time.Instant;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.locks.ReentrantLock;
import java.util.stream.Stream;
import java.util.function.Function;
import java.util.function.Supplier;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.core.task.AsyncTaskExecutor;
import org.springframework.stereotype.Component;

/**
 * cache2k 拥有业务缓存；此处只维护固定数据集的版本与加载互斥信息。 快照先构建后替换，按键补查按真实批次回填，旧代加载不能发布为新代数据。
 */
@Component
@Slf4j
public class WarframeDatasetCache {
    @Resource
    private CacheManager cacheManager;
    @Resource
    private WarframeCacheProperties warframeCacheProperties;
    @Resource(name = "snapshotRebuildExecutor")
    private AsyncTaskExecutor asyncTaskExecutor;

    private final Map<String, State> states = new ConcurrentHashMap<>();
    // 冷加载跨目录串行且可重入。热更新由快照执行器限制并发，不持有嵌套的目录锁。
    private final ReentrantLock coldLoadLock = new ReentrantLock();
    private final AtomicLong projectionVersion = new AtomicLong();

    /**
     * 记录单调递增的数据版本；重复、乱序广播不会撤销较新版本。
     *
     * @param dataset 数据集名称。
     * @param revision 已提交版本。
     */
    public void observe(String dataset, long revision) {
        if (state(dataset).revision.getAndAccumulate(revision, Math::max) < revision)
            projectionVersion.incrementAndGet();
    }

    /** 每次版本推进及新快照真正发布时使旧解析结果失效。 */
    public long projectionVersion() {
        return projectionVersion.get();
    }

    /**
     * 读取不可变轻量快照；已有快照刷新期间继续可用，首次加载失败直接传播。
     *
     * @param dataset 来源隔离的数据集名。
     * @param view 同一数据集中的投影名称。
     * @param loader 只读取本数据集的快照构建器。
     * @return 当前有效快照。
     * @param <T> 不可变投影类型。
     */
    @SuppressWarnings("unchecked")
    public <T> T snapshot(String dataset, String view, Supplier<T> loader) {
        State state = state(dataset);
        Cache cache = region(dataset, WarframeDatasetCacheNames.SNAPSHOTS);
        Snapshot previous = cache.get(view, Snapshot.class);
        if (previous == null) {
            coldLoadLock.lock();
            try {
                previous = cache.get(view, Snapshot.class);
                if (previous == null)
                    return (T)buildSnapshot(dataset, view, cache, state, loader).value();
            } finally {
                coldLoadLock.unlock();
            }
        }
        if (previous.revision() != state.revision.get() && state.rebuildScheduled.compareAndSet(false, true)) {
            try {
                asyncTaskExecutor.execute(() -> {
                    try {
                        Snapshot cached = cache.get(view, Snapshot.class);
                        if (cached != null && cached.revision() != state.revision.get())
                            buildSnapshot(dataset, view, cache, state, loader);
                    } catch (RuntimeException exception) {
                        log.warn("数据集快照重建失败，保留有效快照 dataset={} view={}", dataset, view, exception);
                    } finally {
                        state.rebuildScheduled.set(false);
                    }
                });
            } catch (TaskRejectedException busy) {
                // 其他目录正在刷新时按正常回压处理，保留旧快照，后续查询可重试。
                state.rebuildScheduled.set(false);
            } catch (RuntimeException exception) {
                state.rebuildScheduled.set(false);
                log.warn("数据集重建提交失败，后续查询将重试 dataset={}", dataset, exception);
            }
        }
        return (T)previous.value();
    }

    /**
     * 为已加载的不可变快照建立本地检索投影，不再读库。匹配快照实例，确保投影与本次读到的内容属于同一代。
     *
     * @param dataset 来源数据集。
     * @param view 检索投影名称。
     * @param source 本次查询所用的源快照。
     * @param loader 从该快照构建投影的函数。
     * @param <T> 投影类型。
     * @return 对应该源快照的投影。
     */
    public <T> T project(String dataset, String view, Object source, Supplier<T> loader) {
        Cache cache = region(dataset, WarframeDatasetCacheNames.SNAPSHOTS);
        return cache.get(new ProjectionKey(view, source), loader::get);
    }

    /**
     * 一次收集未命中键，并委托 Repository 真正批量读取；成功的空结果短暂缓存。
     *
     * @param dataset 来源隔离的数据集名。
     * @param keys 已规范化且属于本数据集的业务键。
     * @param loader 一次批量补查，数据库异常须向外传播。
     * @return 仅包含找到的数据，不包含负缓存占位对象。
     * @param <K> 字符串业务键或数据库主键类型。
     * @param <T> 非受管业务投影类型。
     */
    public <K, T> Map<K, T> records(String dataset, Collection<K> keys, Function<Collection<K>, Map<K, T>> loader) {
        if (keys.isEmpty())
            return Map.of();
        State state = state(dataset);
        Cache cache = region(dataset, WarframeDatasetCacheNames.RECORDS);
        LinkedHashSet<K> unique = new LinkedHashSet<>(keys);
        while (true) {
            long revision = state.revision.get();
            Map<K, T> result = new LinkedHashMap<>();
            LinkedHashSet<K> cold = collectRecords(cache, revision, unique, result);
            if (revision != state.revision.get())
                continue;
            if (cold.isEmpty())
                return Collections.unmodifiableMap(result);

            // 热键不参与竞争。只为缺失键按固定顺序加锁，避免交叉批次死锁。
            int[] stripes = cold.stream().mapToInt(key -> Math.floorMod(Objects.hashCode(key), state.locks.length))
                .distinct().sorted().toArray();
            for (int stripe : stripes)
                state.locks[stripe].lock();
            try {
                // 失效后必须释放旧锁并重算缺失集合，不能在旧分段锁内装载新版本。
                if (revision != state.revision.get())
                    continue;
                LinkedHashSet<K> missing = collectRecords(cache, revision, cold, result);
                if (!missing.isEmpty()) {
                    long started = System.nanoTime();
                    Map<K, T> loaded = Objects.requireNonNull(loader.apply(missing), "batch loader result");
                    if (revision != state.revision.get())
                        continue;
                    Instant negativeUntil = Instant.now().plus(warframeCacheProperties.getNegativeTtl());
                    for (K key : missing) {
                        T value = loaded.get(key);
                        cache.put(new RecordKey(revision, key), new CachedRecord(value, negativeUntil));
                        if (value != null)
                            result.put(key, value);
                    }
                    log.debug("数据集批量补查 dataset={} revision={} requested={} found={} elapsedMs={}", dataset, revision,
                        missing.size(), loaded.size(), TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started));
                }
                if (revision == state.revision.get())
                    return Collections.unmodifiableMap(result);
            } finally {
                for (int index = stripes.length - 1; index >= 0; index--)
                    state.locks[stripes[index]].unlock();
            }
        }
    }

    /**
     * 收集记录集合。
     *
     * @param cache 缓存
     * @param revision {@code revision}
     * @param keys 键集合
     * @param hits {@code hits}
     * @return {@code Linked}哈希集合
     */
    @SuppressWarnings("unchecked")
    private static <K, T> LinkedHashSet<K> collectRecords(Cache cache, long revision, Collection<K> keys,
        Map<K, T> hits) {
        LinkedHashSet<K> missing = new LinkedHashSet<>();
        Instant now = Instant.now();
        for (K key : keys) {
            CachedRecord cachedRecord = cache.get(new RecordKey(revision, key), CachedRecord.class);
            if (cachedRecord == null || (cachedRecord.value() == null && !now.isBefore(cachedRecord.negativeUntil()))) {
                missing.add(key);
            } else if (cachedRecord.value() != null) {
                hits.put(key, (T)cachedRecord.value());
            }
        }
        return missing;
    }

    /**
     * 在内存预算内串行构建快照；只发布与当前已知版本一致的结果。
     *
     * @param dataset 数据集名。
     * @param view 投影名。
     * @param cache cache2k 管理的快照区域。
     * @param state 当前数据集版本状态。
     * @param loader 快照构建器。
     * @return 已完成构建的有效快照。
     */
    private Snapshot buildSnapshot(String dataset, String view, Cache cache, State state, Supplier<?> loader) {
        while (true) {
            long revision = state.revision.get();
            long started = System.nanoTime();
            Object value = Objects.requireNonNull(loader.get(), "snapshot loader result");
            if (revision != state.revision.get())
                continue;
            Snapshot next = new Snapshot(revision, value);
            cache.put(view, next);
            projectionVersion.incrementAndGet();
            long size = value instanceof DatasetSnapshotMetrics snapshot ? snapshot.entryCount()
                : value instanceof Map<?, ?> map ? map.size()
                    : value instanceof Collection<?> collection ? collection.size() : -1;
            log.debug("数据集快照构建 dataset={} view={} revision={} entries={} elapsedMs={}", dataset, view, revision, size,
                TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started));
            return next;
        }
    }

    /** @param dataset 数据集名。 @return 固定数据集的轻量版本与互斥状态。 */
    private State state(String dataset) {
        return states.computeIfAbsent(dataset, ignored -> new State());
    }

    /** @param dataset 数据集名。 @param suffix 缓存用途。 @return 预先登记的缓存区域。 */
    private Cache region(String dataset, String suffix) {
        Cache cache = cacheManager.getCache(WarframeDatasetCacheNames.region(dataset, suffix));
        if (cache == null)
            throw new SystemException(WarframeCacheErrorCode.REGION_UNREGISTERED, dataset);
        return cache;
    }

    private static final class State {
        private final AtomicLong revision = new AtomicLong();
        private final AtomicBoolean rebuildScheduled = new AtomicBoolean();
        private final ReentrantLock[] locks =
            Stream.generate(ReentrantLock::new).limit(16).toArray(ReentrantLock[]::new);
    }

    private record Snapshot(long revision, Object value) {
    }

    /** 按快照实例区分投影，避免散列整个数据集及旧代投影被新查询复用。 */
    private record ProjectionKey(String view, Object source) {
        /**
         * 判断两个对象是否具有相同的业务身份或值。
         *
         * @param other {@code other}
         * @return 参与相等判断的值一致时返回 true
         */
        @Override
        public boolean equals(Object other) {
            return other instanceof ProjectionKey key && view.equals(key.view) && source == key.source;
        }

        /**
         * 根据参与相等判断的字段计算哈希值。
         *
         * @return 哈希编码
         */
        @Override
        public int hashCode() {
            return 31 * view.hashCode() + System.identityHashCode(source);
        }
    }

    private record RecordKey(long revision, Object bkey) {
    }

    private record CachedRecord(Object value, Instant negativeUntil) {
    }
}
