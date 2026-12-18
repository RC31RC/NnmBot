package com.nnm.bot.warframe.runtime.service.market.impl;

import static com.nnm.bot.warframe.constant.WarframeCommandCodes.RANKING;
import static com.nnm.bot.warframe.persistent.official.constant.WarframeTextIconKeys.RIVEN;
import static com.nnm.bot.warframe.runtime.constant.WarframeMarketConstants.MARKET_HISTORY_ZONE;
import static com.nnm.bot.warframe.runtime.constant.WarframeMarketConstants.RANKING_REFRESH_HOUR;
import static com.nnm.bot.warframe.runtime.constant.WarframeRivenRefreshConstants.PRICE_HISTORY_DAYS;
import static com.nnm.bot.warframe.runtime.constant.WarframeRivenRefreshConstants.REFRESH_START;
import static com.nnm.bot.warframe.runtime.constant.WarframeRivenRefreshConstants.priceKey;
import static com.nnm.bot.warframe.runtime.constant.WarframeWorldStateDisplayConstants.PLATINUM_CURRENCY_KEY;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.text.CharSequenceUtil;
import com.nnm.bot.common.error.BusinessException;
import com.nnm.bot.warframe.constant.WarframeCacheNames;
import com.nnm.bot.warframe.constant.WarframeDatasetCacheNames;
import com.nnm.bot.warframe.normalization.WarframeNameNormalizer;
import com.nnm.bot.warframe.persistent.curated.constant.WarframeCommunityMappingScope;
import com.nnm.bot.warframe.persistent.curated.service.reference.WarframeCommunityCatalogService;
import com.nnm.bot.warframe.persistent.official.constant.WarframeOfficialDataDomain;
import com.nnm.bot.warframe.persistent.official.pojo.dto.market.WarframeMarketCatalogDTO.ProductDTO;
import com.nnm.bot.warframe.persistent.official.pojo.dto.market.WarframeMarketCatalogDTO;
import com.nnm.bot.warframe.persistent.official.pojo.dto.upgrades.WarframeRivenFamilyDTO;
import com.nnm.bot.warframe.persistent.official.pojo.dto.upgrades.WarframeRivenWeaponDTO;
import com.nnm.bot.warframe.persistent.official.service.market.WarframeMarketCatalogService;
import com.nnm.bot.warframe.persistent.official.service.upgrades.WarframeRivenWeaponService;
import com.nnm.bot.warframe.runtime.cache.WarframeCacheReader;
import com.nnm.bot.warframe.runtime.cache.WarframeMarketRankingCache;
import com.nnm.bot.warframe.runtime.cache.WarframeRivenSharedCache;
import com.nnm.bot.warframe.runtime.cache.dataset.WarframeDatasetCache;
import com.nnm.bot.warframe.runtime.constant.WarframeMarketConstants.MarketErrorCode;
import com.nnm.bot.warframe.runtime.constant.WarframeMarketRankingSubtype;
import com.nnm.bot.warframe.runtime.constant.WarframeRankingCategory;
import com.nnm.bot.warframe.runtime.constant.WarframeRankingOptions.Metric;
import com.nnm.bot.warframe.runtime.constant.WarframeRankingOptions.Period;
import com.nnm.bot.warframe.runtime.constant.WarframeRankingOptions.Rank;
import com.nnm.bot.warframe.runtime.constant.WarframeRivenStatType;
import com.nnm.bot.warframe.runtime.mapper.market.WarframeCurrencyIconMapper;
import com.nnm.bot.warframe.runtime.pojo.dto.market.MarketStatisticDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.market.WarframeMarketPriceSampleDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.market.WarframeMarketStatisticsDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.market.WarframeMarketTradeMetricsDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.riven.WarframeRivenPriceSummaryDTO;
import com.nnm.bot.warframe.runtime.pojo.query.market.WarframeRankingQuery;
import com.nnm.bot.warframe.runtime.pojo.vo.market.WarframeRankingVO.EntryVO;
import com.nnm.bot.warframe.runtime.pojo.vo.market.WarframeRankingVO.GroupVO;
import com.nnm.bot.warframe.runtime.pojo.vo.market.WarframeRankingVO;
import com.nnm.bot.warframe.runtime.service.market.WarframeMarketService;
import com.nnm.bot.warframe.runtime.service.market.WarframeRankingService;
import com.nnm.bot.warframe.runtime.service.worldstate.WarframeWorldStateRecordEnrichmentService;
import jakarta.annotation.Resource;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import lombok.extern.slf4j.Slf4j;
import org.redisson.api.RLock;
import org.springframework.stereotype.Service;

/** 商品榜使用市场成交统计，紫卡继续使用已经发布的低价挂牌日样本。 */
@Service
@Slf4j
public class WarframeRankingServiceImpl implements WarframeRankingService {
    private static final int PAGE_SIZE = 20;
    private static final int OVERVIEW_LIMIT = 3;
    private static final int MARKET_LOOKBACK_DAYS = 7;
    private static final int MAX_CONSECUTIVE_FAILURES = 3;
    private static final Duration MARKET_RETRY_INTERVAL = Duration.ofMinutes(30);
    private static final Duration MARKET_HOURLY_BUCKET = Duration.ofHours(1);
    /** 后台统计请求从开始到开始的最短间隔，为共享上游限额留出命令流量。 */
    private static final Duration MARKET_REQUEST_SPACING = Duration.ofMillis(1250);
    private static final Duration MARKET_STALE_LIMIT = Duration.ofDays(2);
    private static final Duration MARKET_STATISTICS_PUBLICATION_DELAY = Duration.ofMinutes(15);
    private static final String RANKING_CACHE_KEY = "equipment-ranking";
    private static final String CATALOG_CACHE_KEY = "price-ranking-market-catalog";
    private static final String PLATINUM = " 白金";
    private static final String PRIMED_MOD_PREFIX = "Primed ";
    private static final DateTimeFormatter MARKET_SHORT_DATE = DateTimeFormatter.ofPattern("MM-dd");

    /** 已采纳的 Warframe Market 商品身份、名称、标签和图片。 */
    @Resource
    private WarframeMarketCatalogService warframeMarketCatalogService;
    /** 分类结果与本次读取的市场目录实例绑定。 */
    @Resource
    private WarframeDatasetCache warframeDatasetCache;
    /** 提供可采样的紫卡武器目录。 */
    @Resource
    private WarframeRivenWeaponService warframeRivenWeaponService;
    /** 本轮共用的已审核紫卡类别映射。 */
    @Resource
    private WarframeCommunityCatalogService warframeCommunityCatalogService;
    /** 读取市场指定平台的成交统计，并提供当前配置的平台。 */
    @Resource
    private WarframeMarketService warframeMarketService;
    /** 批量读取后台已发布的每日低价中位数。 */
    @Resource
    private WarframeRivenSharedCache warframeRivenSharedCache;
    /** 多实例共用完整或部分已发布的成交摘要。 */
    @Resource
    private WarframeMarketRankingCache warframeMarketRankingCache;
    /** 本地共用已采纳的商品目录和紫卡排序输入。 */
    @Resource
    private WarframeCacheReader warframeCacheReader;
    /** 为榜单中的价格列补充已采纳白金图标。 */
    @Resource
    private WarframeCurrencyIconMapper warframeCurrencyIconMapper;
    /** 复用社区维护的命令和分类图标。 */
    @Resource
    private WarframeWorldStateRecordEnrichmentService warframeWorldStateRecordEnrichmentService;
    /** 市场日序列使用 UTC，今天的排行榜使用北京时间。 */
    @Resource(name = "warframeClock")
    private Clock warframeClock;

    /** {@inheritDoc} 命令只读已发布数据，首次采样期间展示已经覆盖的商品。 */
    @Override
    public WarframeRankingVO ranking(WarframeRankingQuery warframeRankingQuery) {
        WarframeRankingCategory category = warframeRankingQuery.category();
        String platform = warframeMarketService.platform();
        if (category.riven())
            return rivenRanking(warframeRankingQuery, platform);
        List<MarketItem> products = marketCatalog().stream().filter(item -> matches(category, item)).toList();
        Map<String, WarframeMarketPriceSampleDTO> prices = warframeMarketRankingCache.prices(platform,
            products.stream().map(MarketItem::slug).collect(Collectors.toSet()));
        Instant now = warframeClock.instant();
        LocalDate today = LocalDate.ofInstant(now, MARKET_HISTORY_ZONE);
        LocalDate oldestWindow = LocalDate.ofInstant(now, ZoneOffset.UTC).minusDays(MARKET_STALE_LIMIT.toDays());
        boolean currentDay = warframeRankingQuery.period() == Period.TODAY;
        boolean grouped = category == WarframeRankingCategory.OVERVIEW && !warframeRankingQuery.all();
        List<MarketItem> rankedProducts = grouped ? products.stream()
            .filter(item -> WarframeRankingCategory.OVERVIEW_GROUPS.stream().anyMatch(group -> matches(group, item)))
            .toList() : products;
        List<RankedItem> sorted =
            sorted(marketRows(rankedProducts, prices, currentDay, today, oldestWindow, warframeRankingQuery.rank()),
                warframeRankingQuery);
        long sampled =
            prices.values().stream().filter(price -> matchesPeriod(price, currentDay, today, oldestWindow)).count();
        String periodLabel = currentDay ? today.format(MARKET_SHORT_DATE) + " 今日成交（北京时间）" : "最近七个完整 UTC 成交日";
        boolean graded = products.stream().anyMatch(item -> item.maxRank() != null && item.maxRank() > 0);
        String selectedRank = graded ? " · " + warframeRankingQuery.rank().label() : "";
        String coverage = "";
        WarframeRankingQuery displayedQuery = warframeRankingQuery;
        if (currentDay && sorted.isEmpty()) {
            WarframeRankingQuery historicalQuery = new WarframeRankingQuery(category, warframeRankingQuery.metric(),
                Period.WEEK, warframeRankingQuery.rank(), warframeRankingQuery.page(), warframeRankingQuery.ascending(),
                warframeRankingQuery.all());
            List<RankedItem> historical =
                sorted(marketRows(rankedProducts, prices, false, today, oldestWindow, warframeRankingQuery.rank()),
                    historicalQuery);
            if (!historical.isEmpty()) {
                coverage = "今日暂无可排行成交（已采样 " + sampled + "/" + products.size() + " 件） · ";
                displayedQuery = historicalQuery;
                sorted = historical;
                periodLabel = "七日成交参考（完整 UTC 成交日）";
                sampled =
                    prices.values().stream().filter(price -> matchesPeriod(price, false, today, oldestWindow)).count();
            }
        }
        String notice = coverage + platform + " · " + periodLabel + selectedRank + " · 有效排行 " + sorted.size()
            + " 件 · 已采样 " + sampled + "/" + products.size() + " 件";
        if (!grouped)
            return page(displayedQuery,
                category == WarframeRankingCategory.OVERVIEW ? "全部市场排行" : category.label() + "排行", "最低成交价", "加权成交价",
                sorted, notice);
        List<RankedItem> displayedRows = sorted;
        List<GroupVO> groups =
            WarframeRankingCategory.OVERVIEW_GROUPS.stream()
                .map(group -> new GroupVO(group.label(), entries(displayedRows.stream()
                    .filter(row -> matches(group, row.marketItem())).limit(OVERVIEW_LIMIT).toList(), 0)))
                .filter(group -> !group.entries().isEmpty()).toList();
        return board(displayedQuery, "综合排行", "最低成交价", "加权成交价", 1, 1, groups, notice);
    }

    /** 只读已发布的紫卡采样，下一个北京时间四点到来时才切换轮次。 */
    private WarframeRankingVO rivenRanking(WarframeRankingQuery warframeRankingQuery, String platform) {
        WarframeRankingCategory category = warframeRankingQuery.category();
        LocalDate round = warframeRivenSharedCache.refreshDate();
        // 当前轮次逐武器发布。短时间合并同分类读请求，同时降低首批结果屏蔽后续样本的时间。
        Instant minute = warframeClock.instant().truncatedTo(ChronoUnit.MINUTES);
        List<RankedItem> candidates = warframeCacheReader
            .get(WarframeCacheNames.MARKET_STATISTICS, List.of(RANKING_CACHE_KEY, category, platform, round, minute),
                () -> Optional.of(rivenRows(category, platform, round)).filter(CollUtil::isNotEmpty))
            .orElseGet(List::of);
        String title = category == WarframeRankingCategory.RIVEN ? "紫卡排行" : "紫卡排行 · " + category.label();
        return page(warframeRankingQuery, title, "近七日均值", "本轮中位价", sorted(candidates, warframeRankingQuery),
            platform + " · " + round.format(MARKET_SHORT_DATE) + " " + REFRESH_START + " 起（北京时间） · 低价一口价挂牌样本");
    }

    /** 价格和成交量按原始值排序，缺所选指标的商品不参与当页排名。 */
    private static List<RankedItem> sorted(List<RankedItem> candidates, WarframeRankingQuery warframeRankingQuery) {
        Comparator<RankedItem> order =
            Comparator.comparing(item -> item.metric(warframeRankingQuery.metric(), warframeRankingQuery.period()));
        if (!warframeRankingQuery.ascending())
            order = order.reversed();
        return candidates.stream()
            .filter(item -> item.metric(warframeRankingQuery.metric(), warframeRankingQuery.period()) != null)
            .sorted(order.thenComparing(RankedItem::name).thenComparing(RankedItem::key)).toList();
    }

    /** 将排序结果裁成一页，三列价格和数量使用统一的数值来源。 */
    private WarframeRankingVO page(WarframeRankingQuery warframeRankingQuery, String title, String firstMetric,
        String secondMetric, List<RankedItem> sorted, String notice) {
        int totalPages = Math.max(1, Math.ceilDiv(sorted.size(), PAGE_SIZE));
        int page = Math.clamp(warframeRankingQuery.page(), 1, totalPages);
        int offset = (page - 1) * PAGE_SIZE;
        List<EntryVO> entries = entries(sorted.subList(offset, Math.min(offset + PAGE_SIZE, sorted.size())), offset);
        return board(warframeRankingQuery, title, firstMetric, secondMetric, page, totalPages,
            entries.isEmpty() ? List.of() : List.of(new GroupVO(null, entries)), notice);
    }

    /** 分组榜和分页榜使用相同的列标题与单位。 */
    private WarframeRankingVO board(WarframeRankingQuery warframeRankingQuery, String title, String firstMetric,
        String secondMetric, int page, int totalPages, List<GroupVO> groups, String notice) {
        String metric = switch (warframeRankingQuery.metric()) {
            case MINIMUM -> firstMetric;
            case WEIGHTED -> secondMetric;
            case VOLUME -> Metric.VOLUME.label();
            case MEDIAN -> warframeRankingQuery.period() == Period.TODAY ? secondMetric : firstMetric;
        };
        boolean riven = warframeRankingQuery.category().riven();
        String periodLabel = riven ? "" : warframeRankingQuery.period().label();
        String platinumIcon = warframeCurrencyIconMapper.resolve(PLATINUM_CURRENCY_KEY);
        return new WarframeRankingVO(title, firstMetric, secondMetric,
            periodLabel + metric + (warframeRankingQuery.ascending() ? " · 由低到高" : " · 由高到低"), metric,
            warframeRankingQuery.metric() == Metric.VOLUME, riven, page, totalPages, groups,
            groups.isEmpty() ? "当前没有可用统计 · " + notice : notice, platinumIcon,
            headerIcon(warframeRankingQuery.category()), warframeRankingQuery.category().templateKey());
    }

    /** 标题徽记使用已入库的分类图标，紫卡可以沿用游戏内裂罅图标。 */
    private String headerIcon(WarframeRankingCategory category) {
        String key = RANKING + ":" + category.templateKey();
        String categoryIcon = warframeWorldStateRecordEnrichmentService.commandImage(key);
        if (CharSequenceUtil.isNotBlank(categoryIcon))
            return categoryIcon;
        return category.riven() ? warframeCurrencyIconMapper.textIcon(RIVEN)
            : warframeWorldStateRecordEnrichmentService.commandImage(RANKING);
    }

    /** 保留全榜排序位置，综合榜的每个分类独立从第一名开始。 */
    private static List<EntryVO> entries(List<RankedItem> items, int offset) {
        return IntStream.range(0, items.size()).mapToObj(index -> {
            RankedItem item = items.get(index);
            return new EntryVO(offset + index + 1, item.name(), item.iconUrl(), platinum(item.first()),
                platinum(item.second()), item.volume());
        }).toList();
    }

    /** {@inheritDoc} 启动和每天五点共用一把锁，补齐本轮未成功采样的商品。 */
    @Override
    public void refreshMarketPrices() throws InterruptedException {
        String platform = warframeMarketService.platform();
        RLock refreshLock = warframeMarketRankingCache.refreshLock(platform);
        if (!refreshLock.tryLock())
            return;
        try {
            Instant started = warframeClock.instant();
            Instant roundStart = roundStart(started);
            SamplingPace samplingPace = new SamplingPace();
            if (collectPrices(platform, started, roundStart, samplingPace)) {
                // 启动补跑跨过五点时，持锁者补齐新轮次尚未采样的商品。
                Instant finished = warframeClock.instant();
                Instant latestRound = roundStart(finished);
                if (latestRound.isAfter(roundStart))
                    collectPrices(platform, finished, latestRound, samplingPace);
            }
        } finally {
            // 关闭采样时也需要完成 Redis 解锁，让其他实例可以接着补齐。
            boolean interrupted = Thread.interrupted();
            try {
                refreshLock.unlock();
            } finally {
                if (interrupted)
                    Thread.currentThread().interrupt();
            }
        }
    }

    /** 优先补上次未采到的商品，逐项发布；遇到限流或连续失败时停止本次补采。 */
    private boolean collectPrices(String platform, Instant now, Instant roundStart, SamplingPace samplingPace)
        throws InterruptedException {
        long batchStarted = System.nanoTime();
        List<MarketItem> products = marketCatalog();
        Map<String, WarframeMarketPriceSampleDTO> known = warframeMarketRankingCache.prices(platform,
            products.stream().map(MarketItem::slug).collect(Collectors.toSet()));
        List<MarketItem> pending = products.stream().filter(item -> due(known.get(item.slug()), now, roundStart))
            .sorted(Comparator.comparing((MarketItem item) -> {
                WarframeMarketPriceSampleDTO prior = known.get(item.slug());
                return prior == null ? Instant.EPOCH : prior.attemptedAt();
            }).thenComparingInt(item -> samplingPriority(item.category())).thenComparing(MarketItem::slug)).toList();
        int failures = 0;
        int consecutiveFailures = 0;
        int completed = 0;
        for (MarketItem item : pending) {
            samplingPace.awaitNextRequest();
            Instant attemptedAt = warframeClock.instant();
            LocalDate windowEnd =
                LocalDate.ofInstant(attemptedAt.minus(MARKET_STATISTICS_PUBLICATION_DELAY), ZoneOffset.UTC);
            Optional<WarframeMarketStatisticsDTO> response;
            try {
                response = warframeMarketService.fetchRankingStatistics(item.slug());
            } catch (BusinessException exception) {
                if (exception.getCode() != MarketErrorCode.STATISTICS_RATE_LIMITED.getCode())
                    throw exception;
                log.info("市场成交统计已限流，下一轮继续采样 platform={}", platform);
                break;
            }
            checkSamplingInterrupted();
            if (response.isPresent()) {
                warframeMarketRankingCache.publish(platform, item.slug(),
                    sample(response.orElseThrow(), item.subtype(), item.maxRank(), attemptedAt, windowEnd));
                completed++;
                consecutiveFailures = 0;
            } else {
                warframeMarketRankingCache.publish(platform, item.slug(),
                    new WarframeMarketPriceSampleDTO(attemptedAt, null, null, null, null, null, null, null));
                failures++;
                if (++consecutiveFailures >= MAX_CONSECUTIVE_FAILURES)
                    break;
            }
        }
        if (!pending.isEmpty())
            log.info("市场价格采样完成 platform={} completed={} failures={} elapsedMs={}", platform, completed, failures,
                TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - batchStarted));
        return completed + failures == pending.size() && consecutiveFailures < MAX_CONSECUTIVE_FAILURES;
    }

    /** 检查 HTTP 调用返回后是否收到关停信号，中断项留待下一次采集。 */
    private static void checkSamplingInterrupted() throws InterruptedException {
        if (Thread.currentThread().isInterrupted())
            throw new InterruptedException("市场行情刷新已中断");
    }

    /** 同一次采样跨过轮次边界时继续使用相同的请求节奏。 */
    private static final class SamplingPace {
        private long nextRequestNanos = System.nanoTime();

        /** 请求和发布耗时计入间隔，实际发送仍需通过共享主机限流。 */
        private void awaitNextRequest() throws InterruptedException {
            TimeUnit.NANOSECONDS.sleep(nextRequestNanos - System.nanoTime());
            checkSamplingInterrupted();
            nextRequestNanos = System.nanoTime() + MARKET_REQUEST_SPACING.toNanos();
        }
    }

    /** 返回最近一次北京时间五点。 */
    static Instant roundStart(Instant instant) {
        ZonedDateTime today = instant.atZone(MARKET_HISTORY_ZONE).with(LocalTime.of(RANKING_REFRESH_HOUR, 0));
        return (instant.isBefore(today.toInstant()) ? today.minusDays(1) : today).toInstant();
    }

    /** 本轮成功过的商品在重启后跳过，失败项保留短暂的重试间隔。 */
    static boolean due(WarframeMarketPriceSampleDTO prior, Instant now, Instant roundStart) {
        if (prior == null)
            return true;
        if (prior.sampledAt() != null && !prior.sampledAt().isBefore(roundStart))
            return false;
        return prior.attemptedAt().isBefore(roundStart)
            || !prior.attemptedAt().plus(MARKET_RETRY_INTERVAL).isAfter(now);
    }

    /** 缓存完全为空时优先提供常用整套和赋能，随后按尝试时间公平轮转。 */
    private static int samplingPriority(WarframeRankingCategory category) {
        return switch (category) {
            case WARFRAME -> 0;
            case WEAPON, ARCANE -> 1;
            default -> 2;
        };
    }

    /** 同一响应的日序列和小时序列独立聚合，保留零成交与尚未采样的区别。 */
    static WarframeMarketPriceSampleDTO sample(WarframeMarketStatisticsDTO statistics,
        WarframeMarketRankingSubtype subtype, Integer maxRank, Instant attemptedAt, LocalDate windowEnd) {
        LocalDate tradeDate = LocalDate.ofInstant(attemptedAt, MARKET_HISTORY_ZONE);
        RankAggregation history = new RankAggregation(subtype, maxRank);
        Instant windowStart = windowEnd.minusDays(MARKET_LOOKBACK_DAYS).atStartOfDay(ZoneOffset.UTC).toInstant();
        Instant windowFinish = windowEnd.atStartOfDay(ZoneOffset.UTC).toInstant();
        history.add(statistics.days90(), windowStart, windowFinish);
        RankAggregation today = new RankAggregation(subtype, maxRank);
        Instant dayStart = tradeDate.atStartOfDay(MARKET_HISTORY_ZONE).toInstant();
        if (!completedMarketHour(tradeDate, attemptedAt))
            return new WarframeMarketPriceSampleDTO(attemptedAt, attemptedAt, windowEnd, history.base.result(),
                history.maximum(), null, null, null);
        // 小时条目以时段起点标记，只纳入已结束的时段。
        today.add(statistics.hours48(), dayStart, attemptedAt.minus(MARKET_HOURLY_BUCKET).plusNanos(1));
        return new WarframeMarketPriceSampleDTO(attemptedAt, attemptedAt, windowEnd, history.base.result(),
            history.maximum(), tradeDate, today.base.result(), today.maximum());
    }

    /** 目录标签用来分类，行情仍按市场 slug 逐项匹配。 */
    private List<MarketItem> marketCatalog() {
        WarframeMarketCatalogDTO catalog = warframeMarketCatalogService.current();
        return warframeDatasetCache.project(WarframeDatasetCacheNames.official(WarframeOfficialDataDomain.MARKET_ITEM),
            CATALOG_CACHE_KEY, catalog, () -> {
                Map<String, MarketItem> bySlug = new LinkedHashMap<>();
                for (ProductDTO item : catalog.products()) {
                    if (CharSequenceUtil.isBlank(item.slug()))
                        continue;
                    Set<String> tags = item.tags();
                    WarframeRankingCategory category = WarframeRankingCategory.classify(tags);
                    if (!category.acceptsQuote(tags))
                        continue;
                    String englishName = item.englishName();
                    boolean primedMod = category == WarframeRankingCategory.MOD
                        && (CharSequenceUtil.startWithIgnoreCase(englishName, PRIMED_MOD_PREFIX)
                            || CharSequenceUtil.startWith(item.slug(), "primed_"));
                    List<String> subtypes = item.subtypes();
                    WarframeMarketRankingSubtype subtype = WarframeMarketRankingSubtype.standard(category, subtypes);
                    Integer maxRank = item.maxRank() == null ? null : item.maxRank().intValueExact();
                    bySlug.putIfAbsent(item.slug(), new MarketItem(item.slug(), item.name(), item.iconUrl(), category,
                        tags, subtype, maxRank, primedMod));
                }
                return List.copyOf(bySlug.values());
            });
    }

    /** 为可用的成交摘要补齐目录身份，失去时效的摘要不参与排序。 */
    private static List<RankedItem> marketRows(List<MarketItem> products,
        Map<String, WarframeMarketPriceSampleDTO> prices, boolean currentDay, LocalDate today, LocalDate oldestWindow,
        Rank rank) {
        return products.stream().map(item -> {
            WarframeMarketPriceSampleDTO price = prices.get(item.slug());
            if (price == null || !matchesPeriod(price, currentDay, today, oldestWindow))
                return null;
            boolean baseRank = item.maxRank() == null || item.maxRank() == 0 || rank == Rank.ZERO;
            WarframeMarketTradeMetricsDTO metrics = currentDay ? (baseRank ? price.todayBase() : price.todayMax())
                : (baseRank ? price.base() : price.max());
            if (metrics == null || metrics.volume() == 0)
                return null;
            String displayName =
                item.subtype() == null ? item.name() : item.name() + "（" + item.subtype().label() + "）";
            return new RankedItem(item.slug(), displayName, item.iconUrl(), metrics.minimum(),
                metrics.weightedAverage(), metrics.volume(), item);
        }).filter(Objects::nonNull).toList();
    }

    /** 当日榜拒绝跨日样本，历史榜读取最近仍然有效的完整日窗口。 */
    private static boolean matchesPeriod(WarframeMarketPriceSampleDTO price, boolean currentDay, LocalDate today,
        LocalDate oldestWindow) {
        return currentDay ? today.equals(price.tradeDate()) && completedMarketHour(today, price.sampledAt())
            : price.windowEnd() != null && !price.windowEnd().isBefore(oldestWindow);
    }

    /** 保证零点后的首个小时已经结束，旧的凌晨样本只可用于历史榜。 */
    private static boolean completedMarketHour(LocalDate today, Instant sampledAt) {
        return sampledAt != null
            && !sampledAt.isBefore(today.atStartOfDay(MARKET_HISTORY_ZONE).toInstant().plus(MARKET_HOURLY_BUCKET));
    }

    /** 各子榜由已采纳商品标签与英文身份归组。 */
    private static boolean matches(WarframeRankingCategory category, MarketItem item) {
        return category.includes(item.category(), item.tags(), item.primedMod());
    }

    /** 同一紫卡市场族只占一行，七日窗口外的旧缓存不混入行情。 */
    private List<RankedItem> rivenRows(WarframeRankingCategory category, String platform, LocalDate round) {
        Map<String, WarframeRivenWeaponDTO> weapons = new LinkedHashMap<>();
        Map<WarframeCommunityMappingScope, Map<String, List<String>>> mappings =
            warframeCommunityCatalogService.mappingTargets();
        warframeRivenWeaponService.families().stream()
            .filter(family -> CharSequenceUtil.isNotBlank(family.marketSlug()))
            .filter(family -> category.includesRiven(WarframeRivenStatType.resolve(family, mappings)))
            .filter(family -> CharSequenceUtil.isNotBlank(family.selected().nameEn()))
            .sorted(Comparator
                .comparing((WarframeRivenFamilyDTO family) -> !WarframeNameNormalizer.phrase(family.selected().nameEn())
                    .equals(WarframeNameNormalizer.phrase(family.marketSlug().replace('_', ' '))))
                .thenComparing(family -> family.selected().nameEn()))
            .forEach(family -> weapons.putIfAbsent(priceKey(platform, family.marketSlug()), family.selected()));
        Map<String, WarframeRivenPriceSummaryDTO> summaries = warframeRivenSharedCache.priceSummaries(weapons.keySet());
        LocalDate start = round.minusDays(PRICE_HISTORY_DAYS - 1);
        return summaries.entrySet().stream().map(entry -> {
            WarframeRivenPriceSummaryDTO summary = entry.getValue();
            if (summary.windowEnd() == null || summary.windowEnd().isBefore(start)
                || summary.windowEnd().isAfter(round))
                return null;
            WarframeRivenWeaponDTO weapon = weapons.get(entry.getKey());
            BigDecimal currentMedian = summary.windowEnd().equals(round) ? summary.latestMedian() : null;
            return new RankedItem(weapon.uniqueName(),
                CharSequenceUtil.blankToDefault(weapon.nameZh(), weapon.nameEn()), weapon.iconUrl(),
                summary.sevenDayAverage(), currentMedian, null, null);
        }).filter(Objects::nonNull).toList();
    }

    /** 价格字段带统一的市场交易单位。 */
    private static String platinum(BigDecimal value) {
        return value == null ? null : value.stripTrailingZeros().toPlainString() + PLATINUM;
    }

    /** 已采纳的市场目录身份、标题、分类和槽位标签。 */
    private record MarketItem(String slug, String name, String iconUrl, WarframeRankingCategory category,
        Set<String> tags, WarframeMarketRankingSubtype subtype, Integer maxRank, boolean primedMod) {
    }

    /** 价格使用原始数值排序，同一展示投影兼容成交和挂牌各自的列含义。 */
    private record RankedItem(String key, String name, String iconUrl, BigDecimal first, BigDecimal second, Long volume,
        MarketItem marketItem) {
        /** @return 所选列的原始排序数值。 */
        private BigDecimal metric(Metric metric, Period period) {
            return switch (metric) {
                case WEIGHTED -> second;
                case MINIMUM -> first;
                case VOLUME -> volume == null ? null : BigDecimal.valueOf(volume);
                case MEDIAN -> period == Period.TODAY ? second : first;
            };
        }
    }

    /** 对指定窗口按商品规格与等级分别归并市场记录。 */
    private static final class RankAggregation {
        private final String subtypeCode;
        private final Integer maxRank;
        private final TradeAggregate base = new TradeAggregate();
        private final TradeAggregate max = new TradeAggregate();

        /** @param subtype 榜单所用的交易规格；@param maxRank 商品最大强化等级。 */
        private RankAggregation(WarframeMarketRankingSubtype subtype, Integer maxRank) {
            this.subtypeCode = subtype == null ? null : subtype.code();
            this.maxRank = maxRank;
        }

        /** 累加指定半开区间内、规格相符的有效成交。 */
        private void add(List<MarketStatisticDTO> rows, Instant start, Instant finish) {
            Integer baseRank = maxRank == null ? null : 0;
            for (MarketStatisticDTO row : rows) {
                if (row.volume() == null || row.volume() <= 0
                    || !Objects.equals(subtypeCode, CharSequenceUtil.emptyToNull(row.subtype()))
                    || CharSequenceUtil.isBlank(row.datetime()))
                    continue;
                Instant timestamp;
                try {
                    timestamp = OffsetDateTime.parse(row.datetime()).toInstant();
                } catch (DateTimeParseException invalidDate) {
                    continue;
                }
                if (timestamp.isBefore(start) || !timestamp.isBefore(finish))
                    continue;
                if (Objects.equals(baseRank, row.modRank()))
                    base.add(row);
                else if (Objects.equals(maxRank, row.modRank()))
                    max.add(row);
            }
        }

        /** 商品可强化时返回独立满级行情。 */
        private WarframeMarketTradeMetricsDTO maximum() {
            return maxRank == null || maxRank == 0 ? null : max.result();
        }
    }

    /** 只累加当前等级和规格的成交，缺少价格字段时仍可使用成交量。 */
    private static final class TradeAggregate {
        private BigDecimal minimum;
        private BigDecimal weightedTotal = BigDecimal.ZERO;
        private long volume;
        private long weightedVolume;

        /** 收录一个已经确认时点、规格和等级的成交时段。 */
        private void add(MarketStatisticDTO day) {
            volume += day.volume();
            if (day.minimum() != null && day.minimum().signum() > 0)
                minimum = minimum == null ? day.minimum() : minimum.min(day.minimum());
            if (day.weightedAverage() != null && day.weightedAverage().signum() > 0) {
                weightedTotal = weightedTotal.add(day.weightedAverage().multiply(BigDecimal.valueOf(day.volume())));
                weightedVolume += day.volume();
            }
        }

        /** @return 最低成交价及按实际成交量加权后的均价。 */
        private WarframeMarketTradeMetricsDTO result() {
            BigDecimal weighted = weightedVolume == 0 ? null
                : weightedTotal.divide(BigDecimal.valueOf(weightedVolume), 2, RoundingMode.HALF_UP);
            return new WarframeMarketTradeMetricsDTO(minimum, weighted, volume);
        }
    }
}
