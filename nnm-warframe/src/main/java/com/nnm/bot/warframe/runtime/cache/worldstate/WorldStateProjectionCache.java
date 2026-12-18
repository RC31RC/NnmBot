package com.nnm.bot.warframe.runtime.cache.worldstate;

import com.nnm.bot.core.metrics.BotMetrics;
import com.nnm.bot.warframe.constant.WarframeCommandCodes;
import com.nnm.bot.warframe.runtime.cache.dataset.WarframeDatasetCache;
import com.nnm.bot.warframe.runtime.config.cache.WarframeCacheProperties;
import com.nnm.bot.warframe.runtime.pojo.dto.worldstate.WorldStateDTO;
import com.nnm.bot.warframe.runtime.pojo.vo.worldstate.WarframeWorldStateCommandVO;
import io.micrometer.core.instrument.MeterRegistry;
import jakarta.annotation.PreDestroy;
import jakarta.annotation.Resource;
import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;
import org.cache2k.Cache;
import org.cache2k.Cache2kBuilder;
import org.springframework.stereotype.Component;

/** 只复用公开命令的查库解析，玩家展示映射和倒计时仍由每次请求执行。 */
@Component
public class WorldStateProjectionCache {
    private static final Set<String> SUPPORTED = Set.of(WarframeCommandCodes.OSTRONS, WarframeCommandCodes.SOLARIS,
        WarframeCommandCodes.ENTRATI, WarframeCommandCodes.CAVIA, WarframeCommandCodes.HOLDFASTS,
        WarframeCommandCodes.HEX_BOUNTIES, WarframeCommandCodes.TAU_BOUNTIES, WarframeCommandCodes.SYNDICATE_MISSIONS,
        WarframeCommandCodes.FISSURES, WarframeCommandCodes.STEEL_FISSURES, WarframeCommandCodes.VOID_STORMS,
        WarframeCommandCodes.INVASIONS, WarframeCommandCodes.VOID_TRADER);
    private final Cache<Key, WarframeWorldStateCommandVO> projections;

    /** 受管静态资料版本。 */
    @Resource
    private WarframeDatasetCache warframeDatasetCache;
    /** 本机解析耗时和复用次数。 */
    @Resource
    private MeterRegistry meterRegistry;

    /** 仅持有有限轮次的解析结果。 */
    public WorldStateProjectionCache(WarframeCacheProperties warframeCacheProperties) {
        WarframeCacheProperties.CacheRegion config = warframeCacheProperties.getProjections();
        projections = new Cache2kBuilder<Key, WarframeWorldStateCommandVO>() {}.entryCapacity(config.getCapacity())
            .expireAfterWrite(config.getExpireAfterWrite()).build();
    }

    /** 轮次、条目、状态变化和静态数据发布均换键。合并同时解析同一条目的调用。 */
    public WarframeWorldStateCommandVO resolve(String code, WorldStateDTO state, WarframeWorldStateCommandVO raw,
        Supplier<WarframeWorldStateCommandVO> loader) {
        if (raw == null || code == null || !SUPPORTED.contains(code) || state.metadata() == null)
            return loader.get();
        Key key = new Key(code, state.metadata().fetchedAt(), state.metadata().contentDigest(),
            warframeDatasetCache.projectionVersion(), stable(raw.data(), false));
        WarframeWorldStateCommandVO cached = projections.peek(key);
        if (cached != null) {
            BotMetrics.event(meterRegistry, "projection.hit");
            return cached;
        }
        return projections.computeIfAbsent(key, ignored -> {
            BotMetrics.event(meterRegistry, "projection.miss");
            long start = System.nanoTime();
            try {
                return loader.get();
            } finally {
                BotMetrics.duration(meterRegistry, "projection", System.nanoTime() - start);
            }
        });
    }

    /** 只忽略 items 内可从绝对截止时刻精确重算的文本。保留条目次序及过期、即将结束等业务状态。 */
    private static Object stable(Object value, boolean item) {
        if (value instanceof List<?> entries)
            return entries.stream().map(entry -> stable(entry, item)).toList();
        if (!(value instanceof Map<?, ?> fields))
            return value;
        Map<Object, Object> copy = new LinkedHashMap<>();
        fields.forEach((name, field) -> copy.put(name, stable(field, item || "items".equals(name))));
        if (item && fields.get("remaining") instanceof String && fields.get("expiryInstant") instanceof String expiry
            && !expiry.isBlank()) {
            try {
                Instant.parse(expiry);
                copy.remove("remaining");
            } catch (DateTimeParseException ignored) {
                // 无法重算，必须将原文纳入键。
            }
        }
        return copy;
    }

    /** 释放本实例缓存。 */
    @PreDestroy
    public void close() {
        projections.close();
    }

    /** 隔离不同快照和同轮内按当前时间过滤后的条目。 */
    private record Key(String code, Instant fetchedAt, String digest, long revision, Object data) {
    }
}
