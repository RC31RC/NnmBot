package com.nnm.bot.warframe.runtime.cache;

import cn.hutool.core.collection.CollUtil;
import com.nnm.bot.warframe.runtime.constant.WarframeRivenRefreshConstants;
import com.nnm.bot.warframe.runtime.pojo.dto.riven.WarframeRivenMarketGuidanceDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.riven.WarframeRivenMarketGuidancePublicationDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.riven.WarframeRivenMarketGuidancePublicationDTO.TrendDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.riven.WarframeRivenMarketReportDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.riven.WarframeRivenMarketReportDTO.StatisticsDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.riven.WarframeRivenReviewedBoardDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.riven.WarframeRivenReviewBasisDTO.SnapshotDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.riven.WarframeRivenPriceDayDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.riven.WarframeRivenPriceHistoryDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.riven.WarframeRivenPriceSummaryDTO;
import com.nnm.bot.warframe.runtime.constant.WarframeRivenRefreshConstants.Storage;
import io.github.rdt.schedule.ShardItemTemplate.Claim;
import io.github.rdt.schedule.RedisShardFence;
import io.github.rdt.support.JsonCodec;
import io.github.rdt.support.KeySpace;
import jakarta.annotation.Resource;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import org.redisson.api.RBatch;
import org.redisson.api.RFuture;
import org.redisson.api.RMapAsync;
import org.redisson.api.RRateLimiter;
import org.redisson.api.RScript;
import org.redisson.api.RScriptAsync;
import org.redisson.api.RateType;
import org.redisson.api.RedissonClient;
import org.redisson.client.codec.StringCodec;
import org.springframework.stereotype.Component;
import tools.jackson.core.type.TypeReference;

import static com.nnm.bot.warframe.runtime.constant.WarframeMarketConstants.MARKET_HISTORY_ZONE;
import static com.nnm.bot.warframe.runtime.constant.WarframeRivenRefreshConstants.MARKET_GUIDANCE_PREFIX;
import static com.nnm.bot.warframe.runtime.constant.WarframeRivenRefreshConstants.PRICE_HISTORY_DAYS;
import static com.nnm.bot.warframe.runtime.constant.WarframeRivenRefreshConstants.REFRESH_START;
import static com.nnm.bot.warframe.runtime.constant.WarframeRivenRefreshConstants.TASK_ID;
import static com.nnm.bot.warframe.runtime.constant.WarframeRivenRefreshConstants.isPriceKey;

/** 保存北京时间日快照，并约束集群后台任务的外部请求速率。 */
@Component
public class WarframeRivenSharedCache {
    private static final String CHECK_PUBLISH_AUTHORITY = RedisShardFence.REQUIRE_CURRENT + "return 1";
    private static final String REVIEW_PREFIX = "market-review:";
    private static final Duration REVIEW_TTL = Duration.ofDays(30);
    // 覆盖最长挂牌窗口。只要代表武器仍在刷新计划内就续期，来源故障不应中断跨日计分。
    private static final Duration MARKET_GUIDANCE_RETENTION = Duration.ofDays(90);
    // 与采样处于同一任务槽。只读原榜轮次，并发维护通过前一操作编号互斥，重放不延长有效期。
    private static final String SAVE_REVIEW = """
        local last = redis.call('GET', KEYS[1])
        local id = last and cjson.decode(last).operation or ''
        if id == ARGV[1] then return last == ARGV[5] and 1 or 0 end
        if id ~= ARGV[2] then return 0 end
        if ARGV[3] ~= '' and redis.call('HGET', KEYS[2], 'round') ~= ARGV[3] then return 0 end
        redis.call('SET', KEYS[1], ARGV[5], 'EX', ARGV[4])
        return 1
        """;
    private static final String PUBLISHED = "warframe-riven-published";
    private static final String ROUND = "round";
    private static final String RESULT = "result";
    private static final String CARRYOVER_DONE = "carryover-done";
    private static final String PRICE_SUMMARY = "price-summary";
    private static final String MARKET_TREND = "market-trend";
    private static final String MARKET_STATISTICS = "market-statistics";
    private static final Set<String> MARKET_REVIEW_FIELDS = Set.of(ROUND, RESULT, MARKET_STATISTICS);
    private static final Set<String> MARKET_PUBLICATION_FIELDS = Set.of(RESULT, MARKET_TREND);
    private static final Set<String> PUBLICATION_HEAD = Set.of(ROUND, CARRYOVER_DONE, PRICE_SUMMARY);
    private static final Set<String> PUBLICATION_FIELDS = Set.of(ROUND, RESULT, CARRYOVER_DONE);
    private static final Set<String> PRICE_HISTORY_FIELDS = Set.of(ROUND, RESULT, CARRYOVER_DONE, PRICE_SUMMARY);
    private static final int CARRYOVER_BATCH_SIZE = 32;
    private static final String WORK_SUFFIX = ":work:";
    private static final String PUBLISH = Claim.REQUIRE_CURRENT + """
        if ARGV[4] == 'LATEST' then
          local round = redis.call('HGET', KEYS[4], 'round')
          if not round or round < ARGV[3] then
            redis.call('HSET', KEYS[4], 'round', ARGV[3], 'result', ARGV[6], '%1$s', '1')
            if ARGV[7] ~= '' then redis.call('HSET', KEYS[4], '%2$s', ARGV[7]) end
            if ARGV[8] ~= '' then redis.call('HSET', KEYS[4], '%3$s', ARGV[8]) end
            if ARGV[9] ~= '' then redis.call('HSET', KEYS[4], '%4$s', ARGV[9]) end
            if tonumber(ARGV[10]) > 0 then redis.call('PEXPIRE', KEYS[4], ARGV[10]) end
          end
          if not round or round <= ARGV[3] then
            for index = 5, #KEYS do
              redis.call('UNLINK', KEYS[index])
            end
          end
        elseif redis.call('EXISTS', KEYS[4]) == 0 then
          redis.call('SET', KEYS[4], ARGV[6], 'PX', ARGV[5])
        end
        return 1
        """.formatted(CARRYOVER_DONE, PRICE_SUMMARY, MARKET_TREND, MARKET_STATISTICS);
    // 旧键和新键可以跨槽。只对目标做原子比较，后台补录不得覆盖其间已提交的结果。
    private static final String CARRY_FORWARD = """
        local round = redis.call('HGET', KEYS[1], 'round')
        if (round or '') ~= ARGV[1] then return round end
        if redis.call('HEXISTS', KEYS[1], '%1$s') == 0 then
          redis.call('HSET', KEYS[1], 'round', ARGV[2], 'result', ARGV[3], '%1$s', '1')
          if tonumber(ARGV[5]) > 0 then redis.call('PEXPIRE', KEYS[1], ARGV[5]) end
        end
        if ARGV[4] ~= '' and redis.call('HEXISTS', KEYS[1], '%2$s') == 0 then
          redis.call('HSET', KEYS[1], '%2$s', ARGV[4])
        end
        return ARGV[2]
        """.formatted(CARRYOVER_DONE, PRICE_SUMMARY);
    private static final TypeReference<Map<LocalDate, WarframeRivenPriceDayDTO>> PRICE_SERIES =
        new TypeReference<>() {};
    private static final String REFRESH_RATE = "warframe-riven-refresh-rate";
    private static final Duration RATE_INTERVAL = Duration.ofMinutes(1);

    /** 各环境隔离的请求限流键。 */
    @Resource
    private KeySpace keySpace;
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
        RRateLimiter rate = cacheRedisClient.getRateLimiter(keySpace.key(REFRESH_RATE, source));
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

    /** 读取独立核验结果。过期或缺失时展示最新自动榜。 */
    public Optional<WarframeRivenReviewedBoardDTO> reviewed(String slug) {
        String encoded =
            cacheRedisClient.<String>getBucket(publishedKey(REVIEW_PREFIX + slug), StringCodec.INSTANCE).get();
        return Optional.ofNullable(encoded).map(value -> jsonCodec.read(value, WarframeRivenReviewedBoardDTO.class));
    }

    /** 核验只接受已成功发布到当前槽的原榜。一次读取避免跨日取得前一轮日期和新榜。 */
    public SnapshotDTO marketSnapshot(String name) {
        Map<String, String> published = cacheRedisClient
            .<String, String>getMap(publishedKey(name), StringCodec.INSTANCE).getAll(MARKET_REVIEW_FIELDS);
        String payload = published.get(RESULT);
        String statistics = published.get(MARKET_STATISTICS);
        return new SnapshotDTO(published.get(ROUND),
            payload == null ? null : jsonCodec.read(payload, WarframeRivenMarketGuidanceDTO.class),
            WarframeRivenMarketCacheCodec.decode(statistics, StatisticsDTO.class));
    }

    /** 原子替换单个家族的展示榜。手工录入没有原榜轮次，仍校验前一操作编号。 */
    public boolean publishReview(String slug, String name, String previous, String expectedRound,
        WarframeRivenReviewedBoardDTO review) {
        return cacheRedisClient.getScript(StringCodec.INSTANCE).<Boolean>eval(RScript.Mode.READ_WRITE, SAVE_REVIEW,
            RScript.ReturnType.BOOLEAN, List.of(publishedKey(REVIEW_PREFIX + slug), publishedKey(name)),
            review.operation(), previous, Objects.toString(expectedRound, ""), REVIEW_TTL.toSeconds(),
            jsonCodec.write(review));
    }

    /**
     * @param name 武器价格序列的业务键
     * @return 最近一次采样所在七日窗口，键为实际采样日期
     */
    public Map<LocalDate, WarframeRivenPriceDayDTO> history(String name) {
        PublishedSnapshot snapshot = readPublished(name);
        return snapshot == null ? Map.of() : jsonCodec.read(snapshot.payload(), PRICE_SERIES.getType());
    }

    /** 走势在一次 Redis 读取中取出同一轮的曲线和均值。 */
    public WarframeRivenPriceHistoryDTO priceHistory(String name) {
        Map<String, String> fields = cacheRedisClient.<String, String>getMap(publishedKey(name), StringCodec.INSTANCE)
            .getAll(PRICE_HISTORY_FIELDS);
        PublishedSnapshot snapshot = readPublished(name, fields);
        String summary = fields.get(PRICE_SUMMARY);
        return new WarframeRivenPriceHistoryDTO(
            snapshot == null ? Map.of() : jsonCodec.read(snapshot.payload(), PRICE_SERIES.getType()),
            summary == null ? null : jsonCodec.read(summary, WarframeRivenPriceSummaryDTO.class));
    }

    /** 榜单批量读取后台已计算好的摘要，逐日数据由走势命令按武器读取。 */
    public Map<String, WarframeRivenPriceSummaryDTO> priceSummaries(Collection<String> names) {
        if (names.isEmpty())
            return Map.of();
        RBatch batch = cacheRedisClient.createBatch();
        Map<String, RFuture<String>> reads = new HashMap<>();
        for (String name : Set.copyOf(names))
            reads.put(name,
                batch.<String, String>getMap(publishedKey(name), StringCodec.INSTANCE).getAsync(PRICE_SUMMARY));
        batch.execute();
        Map<String, WarframeRivenPriceSummaryDTO> summaries = new HashMap<>();
        reads.forEach((name, read) -> {
            String encodedSummary = read.toCompletableFuture().join();
            if (encodedSummary != null)
                summaries.put(name, jsonCodec.read(encodedSummary, WarframeRivenPriceSummaryDTO.class));
        });
        return summaries;
    }

    /** 后台在同一次读取中取出市场榜单和它对应的续算状态。 */
    public Optional<WarframeRivenMarketGuidancePublicationDTO> marketGuidancePublication(String name) {
        Map<String, String> values = cacheRedisClient.<String, String>getMap(publishedKey(name), StringCodec.INSTANCE)
            .getAll(MARKET_PUBLICATION_FIELDS);
        String encodedGuidance = values.get(RESULT);
        if (encodedGuidance == null)
            return Optional.empty();
        String encodedTrend = values.get(MARKET_TREND);
        return Optional.of(new WarframeRivenMarketGuidancePublicationDTO(
            jsonCodec.read(encodedGuidance, WarframeRivenMarketGuidanceDTO.class),
            WarframeRivenMarketCacheCodec.decode(encodedTrend, TrendDTO.class)));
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
            RMapAsync<String, String> publication = batch.getMap(publishedKey(name), StringCodec.INSTANCE);
            heads.put(name, publication.getAllAsync(PUBLICATION_HEAD));
            // 仅对计划中的自动榜随批次续期。换代表后旧键自然到期，普通查询不续期，也无需扫描全库。
            if (name.startsWith(MARKET_GUIDANCE_PREFIX))
                publication.expireAsync(MARKET_GUIDANCE_RETENTION);
        }
        batch.execute();
        Map<String, String> rounds = new HashMap<>();
        List<String> unchecked = new ArrayList<>();
        heads.forEach((name, read) -> {
            Map<String, String> fields = read.toCompletableFuture().join();
            rounds.put(name, fields.get(ROUND));
            if (!fields.containsKey(CARRYOVER_DONE) || isPriceKey(name) && !fields.containsKey(PRICE_SUMMARY))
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
     * 从旧槽或旧版日序列补录发布快照及价格摘要，保留并发发布的新结果。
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
            if (fields.containsKey(CARRYOVER_DONE) && !isPriceKey(name)) {
                rounds.put(name, fields.get(ROUND));
                continue;
            }
            PublishedSnapshot snapshot = PublishedSnapshot.from(fields);
            if (!fields.containsKey(CARRYOVER_DONE))
                snapshot =
                    combine(name, snapshot, PublishedSnapshot.from(previous.get(name).toCompletableFuture().join()));
            if (snapshot != null) {
                String priceSummary = isPriceKey(name)
                    ? jsonCodec.write(summarize(jsonCodec.read(snapshot.payload(), PRICE_SERIES.getType()),
                        LocalDate.parse(snapshot.round())))
                    : "";
                commits.put(name,
                    scripts.evalAsync(RScript.Mode.READ_WRITE, CARRY_FORWARD, RScript.ReturnType.VALUE,
                        List.of(publishedKey(name)), fields.getOrDefault(ROUND, ""), snapshot.round(),
                        snapshot.payload(), priceSummary, publishedRetentionMillis(name)));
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
        return readPublished(name, fields);
    }

    /** 读取本轮字段所对应的发布结果，旧槽只在后台补录完成前参与读取。 */
    private PublishedSnapshot readPublished(String name, Map<String, String> fields) {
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
        return publish(day, name, storage, value, claim, List.of(), List.of());
    }

    /**
     * 发布新结果，同时回收同槽中由该结果取代的已发布资料。
     *
     * @param day 刷新轮次
     * @param name 新资料的业务键
     * @param value 通过格式与身份校验的结果
     * @param claim 当前执行对资料的认领
     * @param supersededNames 同类型旧结果的业务键
     * @return 认领有效且新结果已发布时返回 true
     */
    public boolean publishReplacing(LocalDate day, String name, Object value, Claim claim,
        List<String> supersededNames) {
        return publish(day, name, Storage.LATEST, value, claim, supersededNames, List.of());
    }

    /**
     * 在同一次受围栏保护的提交里发布结果并释放本轮已消费的独占输入。
     *
     * @param day 刷新轮次
     * @param name 发布结果的业务键
     * @param value 已计算完成的结果
     * @param claim 当前执行的单项认领
     * @param consumedInputs 本轮仅由该结果使用的输入业务键
     * @return Redis 是否接受本次提交
     */
    public boolean publishReleasingInputs(LocalDate day, String name, Object value, Claim claim,
        List<String> consumedInputs) {
        return publish(day, name, Storage.LATEST, value, claim, List.of(), consumedInputs);
    }

    /**
     * 序列化业务结果并在 Redis 上校验当前认领；成功后才会清理被取代的数据。
     *
     * @param day 刷新轮次
     * @param name 业务键
     * @param storage 结果保留方式
     * @param value 业务结果
     * @param claim 当前执行的认领
     * @param supersededNames 可以回收的同槽旧资料
     * @param consumedInputs 可以回收的本轮独占输入
     * @return Redis 是否接受本次结果
     */
    private boolean publish(LocalDate day, String name, Storage storage, Object value, Claim claim,
        List<String> supersededNames, List<String> consumedInputs) {
        String priceSummary = "";
        String marketTrend = "";
        String marketStatistics = "";
        if (value instanceof WarframeRivenPriceDayDTO sample) {
            Map<LocalDate, WarframeRivenPriceDayDTO> series = new HashMap<>(history(name));
            retainPriceWindow(series, day);
            series.put(day, sample);
            priceSummary = jsonCodec.write(summarize(series, day));
            value = series;
        }
        if (value instanceof WarframeRivenMarketReportDTO report) {
            // 在原认领脚本中同时发布，避免重试、跨轮或被接管时把别轮统计交给核验者。
            WarframeRivenMarketGuidancePublicationDTO publication = report.publication();
            marketStatistics = WarframeRivenMarketCacheCodec.encode(report.statistics());
            marketTrend = publication.trend() == null ? "" : WarframeRivenMarketCacheCodec.encode(publication.trend());
            value = publication.guidance();
        }
        long ttl = remaining(day).toMillis();
        String target = storage == Storage.LATEST ? publishedKey(name) : workKey(day, name);
        List<Object> scriptKeys =
            new ArrayList<>(List.of(claim.fence().assignmentKey(), claim.fence().permitKey(), claim.key(), target));
        supersededNames.stream().filter(superseded -> !name.equals(superseded)).map(this::publishedKey)
            .forEach(scriptKeys::add);
        consumedInputs.stream().map(input -> workKey(day, input)).forEach(scriptKeys::add);
        return ttl > 0 && cacheRedisClient.getScript(StringCodec.INSTANCE).<Boolean>eval(RScript.Mode.READ_WRITE,
            PUBLISH, RScript.ReturnType.BOOLEAN, scriptKeys, claim.fence().epoch(), claim.token(), day.toString(),
            storage.name(), ttl, jsonCodec.write(value), priceSummary, marketTrend, marketStatistics,
            publishedRetentionMillis(name));
    }

    /** 发布或补录时在同一脚本内设置自动榜保留期。零表示不改变其他类型的过期策略。 */
    private static long publishedRetentionMillis(String name) {
        return name.startsWith(MARKET_GUIDANCE_PREFIX) ? MARKET_GUIDANCE_RETENTION.toMillis() : 0;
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
        return keySpace.taskResourceKey(TASK_ID, PUBLISHED, name);
    }

    /**
     * 返回上一已发布键。
     *
     * @param name 用于查找或展示的名称
     * @return 对应的上一已发布键
     */
    private String previousPublishedKey(String name) {
        return keySpace.key(PUBLISHED, name);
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

    /** 按发布轮次结算价格榜均值，交易走势继续保留窗口内已计算的日中位数。 */
    private static WarframeRivenPriceSummaryDTO summarize(Map<LocalDate, WarframeRivenPriceDayDTO> series,
        LocalDate day) {
        LocalDate windowStart = day.minusDays(PRICE_HISTORY_DAYS - 1);
        List<BigDecimal> medians =
            series.entrySet().stream().filter(row -> !row.getKey().isBefore(windowStart) && !row.getKey().isAfter(day))
                .map(row -> row.getValue().price()).filter(Objects::nonNull).toList();
        BigDecimal average = medians.isEmpty() ? null : medians.stream().reduce(BigDecimal.ZERO, BigDecimal::add)
            .divide(BigDecimal.valueOf(medians.size()), 2, RoundingMode.HALF_UP);
        WarframeRivenPriceDayDTO latest = series.get(day);
        return new WarframeRivenPriceSummaryDTO(day, average, latest == null ? null : latest.price());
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
