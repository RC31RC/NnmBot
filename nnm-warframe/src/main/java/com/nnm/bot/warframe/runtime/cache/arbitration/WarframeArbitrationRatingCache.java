package com.nnm.bot.warframe.runtime.cache.arbitration;

import com.nnm.bot.warframe.runtime.pojo.dto.arbitration.ArbitrationRatingDayDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.arbitration.ArbitrationRatingsDTO;
import io.github.rdt.exception.RdtSerializationException;
import io.github.rdt.support.JsonCodec;
import io.github.rdt.support.KeySpace;
import jakarta.annotation.Resource;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;
import lombok.extern.slf4j.Slf4j;
import org.redisson.api.RBucket;
import org.redisson.api.RedissonClient;
import org.redisson.client.codec.StringCodec;
import org.springframework.stereotype.Component;

import static com.nnm.bot.warframe.runtime.constant.ArbitrationConstants.RATING_DAYS;
import static com.nnm.bot.warframe.runtime.constant.ArbitrationConstants.RATING_ZONE;

/** 每个完整比赛日可续采，只有全部校验完成的统计结果可被查询。 */
@Component
@Slf4j
public class WarframeArbitrationRatingCache {
    private static final String DAY_KEYS = "warframe-arbitration-day";
    private static final String PUBLICATION = "warframe-arbitration-ratings";
    private static final String LATEST = "latest";
    private static final int READ_BATCH_DAYS = 10;

    /** 业务缓存独立使用仲裁键，不枚举、不清理其他采样目录。 */
    @Resource(name = "rdtCacheRedis")
    private RedissonClient cacheRedisClient;
    /** 复用当前部署的 Redis 命名空间。 */
    @Resource
    private KeySpace keySpace;
    /** 日样本和发布快照分别按固定类型读写。 */
    @Resource
    private JsonCodec jsonCodec;
    /** 重查旧日期时仍按原比赛日计算过期时间。 */
    @Resource
    private Clock warframeClock;
    private final AtomicReference<ArbitrationRatingsDTO> current = new AtomicReference<>();

    /** 命令、管理端和订阅只取本实例引用，首次成功同步前返回空。 */
    public ArbitrationRatingsDTO current() {
        return current.get();
    }

    /** 各实例只同步一个汇总键。即便本机有结果，Redis 丢失时也需要自动重建。 */
    public ArbitrationRatingsDTO reload() {
        ArbitrationRatingsDTO shared = decodePublication(publication().get());
        if (shared != null)
            accept(shared);
        return shared;
    }

    /** 损坏的共享结果不能覆盖本地有效快照，也不能阻止下一次采集修复它。 */
    private ArbitrationRatingsDTO decodePublication(String raw) {
        if (raw == null)
            return null;
        try {
            return jsonCodec.read(raw, ArbitrationRatingsDTO.class);
        } catch (RdtSerializationException exception) {
            log.warn("仲裁评级汇总校验失败，等待重新采集", exception);
            return null;
        }
    }

    /** 只在采集线程批量读取本轮窗口，限制一次解码的体积。损坏的单日将被重新采集。 */
    public Map<LocalDate, ArbitrationRatingDayDTO> days(LocalDate from, LocalDate today) {
        Map<LocalDate, ArbitrationRatingDayDTO> days = new HashMap<>();
        for (LocalDate start = from; start.isBefore(today); start = start.plusDays(READ_BATCH_DAYS)) {
            LocalDate end = start.plusDays(READ_BATCH_DAYS);
            Map<String, LocalDate> requested = new HashMap<>();
            start.datesUntil(end.isAfter(today) ? today : end).forEach(day -> requested.put(dayKey(day), day));
            Map<String, String> values =
                cacheRedisClient.getBuckets(StringCodec.INSTANCE).get(requested.keySet().toArray(String[]::new));
            values.forEach((key, value) -> {
                LocalDate day = requested.get(key);
                try {
                    ArbitrationRatingDayDTO stored = jsonCodec.read(value, ArbitrationRatingDayDTO.class);
                    if (stored != null && day.equals(stored.day()) && !stored.checkedOn().isAfter(today))
                        days.put(day, stored);
                } catch (RdtSerializationException exception) {
                    log.warn("仲裁单日缓存无效，将重新采集 day={}", day, exception);
                }
            });
        }
        return days;
    }

    /** 滑出窗口的次日零点回收，断点重试不会延长过期日。 */
    public void saveDay(ArbitrationRatingDayDTO batch) {
        Duration ttl = Duration.between(warframeClock.instant(),
            batch.day().plusDays(RATING_DAYS + 1L).atStartOfDay(ZoneId.of(RATING_ZONE)).toInstant());
        if (ttl.isPositive())
            cacheRedisClient.<String>getBucket(dayKey(batch.day()), StringCodec.INSTANCE).set(jsonCodec.write(batch),
                ttl);
    }

    /** 只撤销本次读到的错误断点，已被其他任务修复的比赛日保持不变。 */
    public void discardDay(ArbitrationRatingDayDTO invalid) {
        cacheRedisClient.<String>getBucket(dayKey(invalid.day()), StringCodec.INSTANCE)
            .compareAndSet(jsonCodec.write(invalid), null);
    }

    /** 一次 CAS 发布整个汇总，不给最后成功结果设短期过期时间，也不允许过期任务覆盖更新轮次。 */
    public void publish(ArbitrationRatingsDTO next) {
        RBucket<String> bucket = publication();
        String previous = bucket.get();
        ArbitrationRatingsDTO shared = decodePublication(previous);
        if (shared != null && !shared.through().isBefore(next.through())) {
            accept(shared);
            return;
        }
        if (bucket.compareAndSet(previous, jsonCodec.write(next))) {
            accept(next);
            return;
        }
        ArbitrationRatingsDTO winner = reload();
        if (winner == null || winner.through().isBefore(next.through()))
            throw new IllegalStateException("仲裁评级发布冲突，等待重新核对");
    }

    /** 本地定时读取可能与采集完成交错，不能把较旧的结果换回来。 */
    private void accept(ArbitrationRatingsDTO next) {
        current.accumulateAndGet(next, (previous, candidate) -> {
            if (previous == null || candidate.through().isAfter(previous.through()))
                return candidate;
            if (candidate.through().equals(previous.through())
                && candidate.publishedAt().isAfter(previous.publishedAt()))
                return candidate;
            return previous;
        });
    }

    /** @return 全集群唯一的仲裁汇总键。 */
    private RBucket<String> publication() {
        return cacheRedisClient.getBucket(keySpace.key(PUBLICATION, LATEST), StringCodec.INSTANCE);
    }

    /** @return 按比赛日分隔的断点键。 */
    private String dayKey(LocalDate day) {
        return keySpace.key(DAY_KEYS, day.toString());
    }
}
