package com.nnm.bot.warframe.runtime.cache;

import cn.hutool.core.collection.CollUtil;
import com.nnm.bot.warframe.runtime.constant.WarframeRivenRefreshConstants;
import com.nnm.bot.warframe.runtime.pojo.dto.riven.WarframeRivenPriceDayDTO;
import com.nnm.bot.warframe.runtime.constant.WarframeRivenRefreshConstants.Storage;
import io.github.rdt.schedule.ShardItemTemplate.Claim;
import io.github.rdt.schedule.RedisShardFence;
import io.github.rdt.support.JsonCodec;
import io.github.rdt.support.KeySpace;
import jakarta.annotation.Resource;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import org.redisson.api.RBatch;
import org.redisson.api.RFuture;
import org.redisson.api.RRateLimiter;
import org.redisson.api.RScript;
import org.redisson.api.RScriptAsync;
import org.redisson.api.RateType;
import org.redisson.api.RedissonClient;
import org.redisson.client.codec.StringCodec;
import org.springframework.stereotype.Component;
import tools.jackson.core.type.TypeReference;

import static com.nnm.bot.warframe.runtime.constant.WarframeMarketConstants.MARKET_HISTORY_ZONE;
import static com.nnm.bot.warframe.runtime.constant.WarframeRivenRefreshConstants.PRICE_HISTORY_DAYS;
import static com.nnm.bot.warframe.runtime.constant.WarframeRivenRefreshConstants.REFRESH_START;
import static com.nnm.bot.warframe.runtime.constant.WarframeRivenRefreshConstants.TASK_ID;
import static com.nnm.bot.warframe.runtime.constant.WarframeRivenRefreshConstants.isPriceKey;

/** 保存北京时间日快照，并约束集群后台任务的外部请求速率。 */
@Component
public class WarframeRivenSharedCache {
    private static final String CHECK_PUBLISH_AUTHORITY = RedisShardFence.REQUIRE_CURRENT + "return 1";
    private static final String PUBLISHED = "warframe-riven-published";
    private static final String ROUND = "round";
    private static final String RESULT = "result";
    private static final String CARRYOVER_DONE = "carryover-done";
    private static final Set<String> PUBLICATION_HEAD = Set.of(ROUND, CARRYOVER_DONE);
    private static final Set<String> PUBLICATION_FIELDS = Set.of(ROUND, RESULT, CARRYOVER_DONE);
    private static final int CARRYOVER_BATCH_SIZE = 32;
    private static final String WORK_SUFFIX = ":work:";
    private static final String PUBLISH = Claim.REQUIRE_CURRENT + """
        if ARGV[4] == 'LATEST' then
          local round = redis.call('HGET', KEYS[4], 'round')
          if not round or round < ARGV[3] then
            redis.call('HSET', KEYS[4], 'round', ARGV[3], 'result', ARGV[6], '%s', '1')
          end
        elseif redis.call('EXISTS', KEYS[4]) == 0 then
          redis.call('SET', KEYS[4], ARGV[6], 'PX', ARGV[5])
        end
        return 1
        """.formatted(CARRYOVER_DONE);
    // 旧键和新键可以跨槽。只对目标做原子比较，后台补录不得覆盖其间已提交的结果。
    private static final String CARRY_FORWARD = """
        local round = redis.call('HGET', KEYS[1], 'round')
        if redis.call('HEXISTS', KEYS[1], '%1$s') == 1 or (round or '') ~= ARGV[1] then return round end
        redis.call('HSET', KEYS[1], 'round', ARGV[2], 'result', ARGV[3], '%1$s', '1')
        return ARGV[2]
        """.formatted(CARRYOVER_DONE);
    private static final TypeReference<Map<LocalDate, WarframeRivenPriceDayDTO>> PRICE_SERIES =
        new TypeReference<>() {};
    private static final String REFRESH_RATE = "warframe-riven-refresh-rate";
    private static final Duration RATE_INTERVAL = Duration.ofMinutes(1);

    /** 各环境隔离的请求限流键。 */
    @Resource
    private KeySpace keys;
    /** 最近发布结果和采样日共用 RDT 的 JSON 编码。 */
    @Resource
    private JsonCodec jsonCodec;
    /** 已发布结果、日内输入与 RDT 单项认领共用缓存库，确保发布脚本可以原子校验。 */
    @Resource(name = "rdtCacheRedis")
    private RedissonClient cacheRedisClient;
    /** 日快照的日期和失效边界。 */
    @Resource(name = "warframeClock")
    private Clock clock;

    /** @return 当前北京时间刷新轮次所属日期。 */
    public LocalDate refreshDate() {
        return WarframeRivenRefreshConstants.refreshDate(clock.instant());
    }

    /**
     * 查询来源是否可立即发送一个请求，均匀分布每分钟额度。
     *
     * @param source 上游来源
     * @param perMinute 集群每分钟上限
     * @return 能否立即发送
     */
    public boolean tryRequest(String source, int perMinute) {
        Duration spacing = Duration.ofMillis(Math.ceilDiv(RATE_INTERVAL.toMillis(), perMinute));
        RRateLimiter rate = cacheRedisClient.getRateLimiter(keys.key(REFRESH_RATE, source));
        rate.trySetRate(RateType.OVERALL, 1, spacing, RATE_INTERVAL.multipliedBy(2));
        return rate.tryAcquire();
    }

    /**
     * @param day 快照所属日期
     * @param name 数据业务键
     * @param type 数据类型
     * @param <T> 快照类型
     * @return 已发布的快照
     */
    public <T> Optional<T> get(LocalDate day, String name, Class<T> type) {
        String encoded = cacheRedisClient.<String>getBucket(workKey(day, name), StringCodec.INSTANCE).get();
        return Optional.ofNullable(encoded).map(value -> jsonCodec.read(value, type));
    }

    /**
     * @param name 推荐资料的业务键
     * @param type 后台发布的数据类型
     * @param <T> 推荐快照类型
     * @return 最近成功发布的结果，跨刷新轮次可读
     */
    public <T> Optional<T> latest(String name, Class<T> type) {
        PublishedSnapshot publishedSnapshot = readPublished(name);
        return publishedSnapshot == null ? Optional.empty()
            : Optional.ofNullable(jsonCodec.read(publishedSnapshot.payload(), type));
    }

    /**
     * @param name 武器价格序列的业务键
     * @return 最近一次采样所在七日窗口，键为实际采样日期
     */
    public Map<LocalDate, WarframeRivenPriceDayDTO> history(String name) {
        PublishedSnapshot snapshot = readPublished(name);
        return snapshot == null ? Map.of() : jsonCodec.read(snapshot.payload(), PRICE_SERIES.getType());
    }

    /**
     * @param day 快照所属日期
     * @param names 待检查的当轮中间资料
     * @return 尚未写入的工作数据键
     */
    public Set<String> missingInputs(LocalDate day, Collection<String> names) {
        if (names.isEmpty())
            return Set.of();
        RBatch batch = cacheRedisClient.createBatch();
        Map<String, RFuture<Boolean>> checks = new HashMap<>();
        for (String name : Set.copyOf(names))
            checks.put(name, batch.getBucket(workKey(day, name), StringCodec.INSTANCE).isExistsAsync());
        batch.execute();
        return checks.entrySet().stream().filter(entry -> !entry.getValue().toCompletableFuture().join())
            .map(Map.Entry::getKey).collect(Collectors.toUnmodifiableSet());
    }

    /**
     * 持有认领后核对业务结果，避免在接管或提交响应丢失时再次向来源请求。
     *
     * @param day 需要的刷新日期
     * @param name 业务键
     * @param storage 结果保留方式
     * @return 按要求已经可用时返回 true
     */
    public boolean available(LocalDate day, String name, Storage storage) {
        if (storage == Storage.ROUND)
            return cacheRedisClient.getBucket(workKey(day, name), StringCodec.INSTANCE).isExists();
        String round = cacheRedisClient.<String, String>getMap(publishedKey(name), StringCodec.INSTANCE).get(ROUND);
        return !needsPublication(round, day.toString());
    }

    /**
     * 后台批量承接旧槽的发布结果，再核对未完成的结果。
     *
     * @param names 武器结果键
     * @param day 所需刷新日期，启动核对时传空即可沿用已有结果
     * @return 尚未发布或早于所需日期的键
     */
    public Set<String> missingPublished(Collection<String> names, LocalDate day) {
        if (names.isEmpty())
            return Set.of();
        RBatch batch = cacheRedisClient.createBatch();
        Map<String, RFuture<Map<String, String>>> heads = new HashMap<>();
        for (String name : Set.copyOf(names)) {
            heads.put(name,
                batch.<String, String>getMap(publishedKey(name), StringCodec.INSTANCE).getAllAsync(PUBLICATION_HEAD));
        }
        batch.execute();
        Map<String, String> rounds = new HashMap<>();
        List<String> unchecked = new ArrayList<>();
        heads.forEach((name, read) -> {
            Map<String, String> fields = read.toCompletableFuture().join();
            rounds.put(name, fields.get(ROUND));
            if (!fields.containsKey(CARRYOVER_DONE))
                unchecked.add(name);
        });
        // 启动或每日后台核对时分批补录。命令读取期间可直接用旧快照。
        for (List<String> page : CollUtil.split(unchecked, CARRYOVER_BATCH_SIZE))
            carryForward(page, rounds);
        String expected = day == null ? null : day.toString();
        return rounds.entrySet().stream().filter(entry -> needsPublication(entry.getValue(), expected))
            .map(Map.Entry::getKey).collect(Collectors.toUnmodifiableSet());
    }

    /**
     * 在缓存键切换时尝试补录旧快照，并保留已发布的新结果。
     *
     * @param names 名称集合
     * @param rounds {@code rounds}
     */
    private void carryForward(List<String> names, Map<String, String> rounds) {
        RBatch read = cacheRedisClient.createBatch();
        Map<String, RFuture<Map<String, String>>> current = new HashMap<>();
        Map<String, RFuture<Map<String, String>>> previous = new HashMap<>();
        for (String name : names) {
            current.put(name,
                read.<String, String>getMap(publishedKey(name), StringCodec.INSTANCE).getAllAsync(PUBLICATION_FIELDS));
            previous.put(name, read.<String, String>getMap(previousPublishedKey(name), StringCodec.INSTANCE)
                .getAllAsync(PUBLICATION_FIELDS));
        }
        read.execute();
        RBatch update = cacheRedisClient.createBatch();
        RScriptAsync scripts = update.getScript(StringCodec.INSTANCE);
        Map<String, RFuture<String>> commits = new HashMap<>();
        for (String name : names) {
            Map<String, String> fields = current.get(name).toCompletableFuture().join();
            if (fields.containsKey(CARRYOVER_DONE)) {
                rounds.put(name, fields.get(ROUND));
                continue;
            }
            PublishedSnapshot snapshot = combine(name, PublishedSnapshot.from(fields),
                PublishedSnapshot.from(previous.get(name).toCompletableFuture().join()));
            if (snapshot != null) {
                commits.put(name, scripts.evalAsync(RScript.Mode.READ_WRITE, CARRY_FORWARD, RScript.ReturnType.VALUE,
                    List.of(publishedKey(name)), fields.getOrDefault(ROUND, ""), snapshot.round(), snapshot.payload()));
            }
        }
        if (!commits.isEmpty()) {
            update.execute();
            commits.forEach((name, result) -> rounds.put(name, result.toCompletableFuture().join()));
        }
    }

    /**
     * 读取已发布。
     *
     * @param name 用于查找或展示的名称
     * @return 已发布快照
     */
    private PublishedSnapshot readPublished(String name) {
        Map<String, String> fields = cacheRedisClient.<String, String>getMap(publishedKey(name), StringCodec.INSTANCE)
            .getAll(PUBLICATION_FIELDS);
        PublishedSnapshot current = PublishedSnapshot.from(fields);
        if (fields.containsKey(CARRYOVER_DONE))
            return current;
        PublishedSnapshot previous = PublishedSnapshot.from(cacheRedisClient
            .<String, String>getMap(previousPublishedKey(name), StringCodec.INSTANCE).getAll(PUBLICATION_FIELDS));
        return combine(name, current, previous);
    }

    /**
     * 合并可继续读到的旧快照与已经发布的最新结果。
     *
     * @param name 用于查找或展示的名称
     * @param current 当前
     * @param previous 上一
     * @return 已发布快照
     */
    private PublishedSnapshot combine(String name, PublishedSnapshot current, PublishedSnapshot previous) {
        if (current == null || previous == null)
            return current == null ? previous : current;
        boolean currentIsLatest = current.round().compareTo(previous.round()) >= 0;
        PublishedSnapshot newest = currentIsLatest ? current : previous;
        if (!isPriceKey(name))
            return newest;
        PublishedSnapshot older = currentIsLatest ? previous : current;
        Map<LocalDate, WarframeRivenPriceDayDTO> series =
            new HashMap<>(jsonCodec.read(older.payload(), PRICE_SERIES.getType()));
        series.putAll(jsonCodec.read(newest.payload(), PRICE_SERIES.getType()));
        retainPriceWindow(series, LocalDate.parse(newest.round()));
        return new PublishedSnapshot(newest.round(), jsonCodec.write(series));
    }

    private record PublishedSnapshot(String round, String payload) {
        /**
         * 使用给定数据构造已发布快照。
         *
         * @param fields {@code fields}
         * @return 已发布快照
         */
        static PublishedSnapshot from(Map<String, String> fields) {
            String round = fields.get(ROUND);
            String payload = fields.get(RESULT);
            return round == null || payload == null ? null : new PublishedSnapshot(round, payload);
        }
    }

    /**
     * 在紫卡缓存中发布业务结果。Redis 校验认领和写入在同一条脚本完成。
     *
     * @param day 刷新轮次
     * @param name 业务键
     * @param storage 结果保留方式
     * @param value 业务计算结果
     * @param claim RDT 发放的本项认领
     * @return 成功保存或本轮结果已存在时返回 true，认领失效时返回 false
     */
    public boolean publish(LocalDate day, String name, Storage storage, Object value, Claim claim) {
        if (value instanceof WarframeRivenPriceDayDTO sample) {
            Map<LocalDate, WarframeRivenPriceDayDTO> series = new HashMap<>(history(name));
            retainPriceWindow(series, day);
            series.put(day, sample);
            value = series;
        }
        long ttl = remaining(day).toMillis();
        String target = storage == Storage.LATEST ? publishedKey(name) : workKey(day, name);
        return ttl > 0 && cacheRedisClient.getScript(StringCodec.INSTANCE).<Boolean>eval(RScript.Mode.READ_WRITE,
            PUBLISH, RScript.ReturnType.BOOLEAN,
            List.of(claim.fence().assignmentKey(), claim.fence().permitKey(), claim.key(), target),
            claim.fence().epoch(), claim.token(), day.toString(), storage.name(), ttl, jsonCodec.write(value));
    }

    /**
     * @param day 刷新轮次
     * @return 本轮剩余时间，轮次已切换时为零
     */
    public Duration remaining(LocalDate day) {
        Instant now = clock.instant();
        return WarframeRivenRefreshConstants.refreshDate(now).equals(day)
            ? Duration.between(now, day.plusDays(1).atTime(REFRESH_START).atZone(MARKET_HISTORY_ZONE).toInstant())
            : Duration.ZERO;
    }

    /**
     * 确认本次执行仍具备写入权限。在单项认领被其他执行接手时，用来区分整次执行失效。
     *
     * @param redisShardFence 本次执行的 Redis 写入围栏
     * @return Redis 中的执行围栏和短期写入令牌仍有效时返回 true
     */
    public boolean hasPublishAuthority(RedisShardFence redisShardFence) {
        return redisShardFence != null && cacheRedisClient.getScript(StringCodec.INSTANCE).<Boolean>eval(
            RScript.Mode.READ_WRITE, CHECK_PUBLISH_AUTHORITY, RScript.ReturnType.BOOLEAN,
            List.of(redisShardFence.assignmentKey(), redisShardFence.permitKey()), redisShardFence.epoch());
    }

    /**
     * 判断目标资料是否缺失或需要当日版本。
     *
     * @param publishedRound 已发布轮次
     * @param requestedRound 请求的轮次
     * @return 目标资料是否缺失或需要当日版本
     */
    private static boolean needsPublication(String publishedRound, String requestedRound) {
        return publishedRound == null || (requestedRound != null && publishedRound.compareTo(requestedRound) < 0);
    }

    /**
     * 返回已发布键。
     *
     * @param name 用于查找或展示的名称
     * @return 对应的已发布键
     */
    private String publishedKey(String name) {
        return keys.taskResourceKey(TASK_ID, PUBLISHED, name);
    }

    /**
     * 返回上一已发布键。
     *
     * @param name 用于查找或展示的名称
     * @return 对应的上一已发布键
     */
    private String previousPublishedKey(String name) {
        return keys.key(PUBLISHED, name);
    }

    /**
     * 把价格样本限制在配置的日历史窗口内。
     *
     * @param series {@code series}
     * @param day 统计、缓存或查询使用的业务日期
     */
    private static void retainPriceWindow(Map<LocalDate, WarframeRivenPriceDayDTO> series, LocalDate day) {
        LocalDate first = day.minusDays(PRICE_HISTORY_DAYS - 1);
        series.keySet().removeIf(date -> date.isBefore(first) || date.isAfter(day));
    }

    /**
     * 返回工作项键。
     *
     * @param day 统计、缓存或查询使用的业务日期
     * @param name 用于查找或展示的名称
     * @return 对应的工作项键
     */
    private String workKey(LocalDate day, String name) {
        return publishedKey(name) + WORK_SUFFIX + day;
    }

}
