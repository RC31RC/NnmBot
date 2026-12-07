package com.nnm.bot.warframe.runtime.service.market.impl;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.text.CharSequenceUtil;
import com.nnm.bot.warframe.constant.WarframeCacheNames;
import com.nnm.bot.warframe.normalization.WarframeNameNormalizer;
import com.nnm.bot.warframe.persistent.official.constant.WarframeOfficialDataDomain;
import com.nnm.bot.warframe.persistent.official.pojo.dto.market.OfficialMarketItemDTO;
import com.nnm.bot.warframe.persistent.official.pojo.dto.record.WarframeOfficialRecordReadDTO;
import com.nnm.bot.warframe.persistent.official.pojo.dto.upgrades.WarframeRivenFamilyDTO;
import com.nnm.bot.warframe.persistent.official.pojo.dto.upgrades.WarframeRivenWeaponDTO;
import com.nnm.bot.warframe.persistent.official.service.record.WarframeOfficialRecordReadService;
import com.nnm.bot.warframe.persistent.official.service.upgrades.WarframeRivenWeaponService;
import com.nnm.bot.warframe.runtime.cache.WarframeCacheReader;
import com.nnm.bot.warframe.runtime.cache.WarframeMarketRankingCache;
import com.nnm.bot.warframe.runtime.cache.WarframeRivenSharedCache;
import com.nnm.bot.warframe.runtime.constant.WarframeRankingCategory;
import com.nnm.bot.warframe.runtime.constant.WarframeMarketRankingSubtype;
import com.nnm.bot.warframe.runtime.mapper.market.WarframeMarketItemMapper;
import com.nnm.bot.warframe.runtime.pojo.dto.market.MarketStatisticDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.market.WarframeMarketPriceSampleDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.market.WarframeMarketStatisticsDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.riven.WarframeRivenPriceSummaryDTO;
import com.nnm.bot.warframe.runtime.pojo.query.market.WarframeRankingQuery;
import com.nnm.bot.warframe.runtime.pojo.vo.market.WarframeRankingVO;
import com.nnm.bot.warframe.runtime.pojo.vo.market.WarframeRankingVO.EntryVO;
import com.nnm.bot.warframe.runtime.service.market.WarframeMarketService;
import com.nnm.bot.warframe.runtime.service.market.WarframeRankingService;
import jakarta.annotation.Resource;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeParseException;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import lombok.extern.slf4j.Slf4j;
import org.redisson.api.RLock;
import org.springframework.stereotype.Service;

import static com.nnm.bot.warframe.runtime.constant.WarframeRivenRefreshConstants.PRICE_HISTORY_DAYS;
import static com.nnm.bot.warframe.runtime.constant.WarframeRivenRefreshConstants.priceKey;

/** 商品榜使用市场成交统计，紫卡继续使用已经发布的低价挂牌日样本。 */
@Service
@Slf4j
public class WarframeRankingServiceImpl implements WarframeRankingService {
    private static final int PAGE_SIZE = 20;
    private static final int MARKET_LOOKBACK_DAYS = 7;
    private static final int MAX_CONSECUTIVE_FAILURES = 3;
    private static final Duration MARKET_REQUEST_SPACING = Duration.ofMillis(1250);
    private static final Duration MARKET_STALE_LIMIT = Duration.ofDays(2);
    private static final Duration MARKET_STATISTICS_PUBLICATION_DELAY = Duration.ofMinutes(15);
    private static final String RANKING_CACHE_KEY = "equipment-ranking";
    private static final String CATALOG_CACHE_KEY = "price-ranking-market-catalog";
    private static final String PLATINUM = " 白金";

    /** 已采纳的 Warframe Market 商品身份、名称、标签和图片。 */
    @Resource
    private WarframeOfficialRecordReadService officialCatalog;
    /** 提供可采样的紫卡武器目录。 */
    @Resource
    private WarframeRivenWeaponService weaponCatalog;
    /** 读取市场指定平台的成交统计，并提供当前配置的平台。 */
    @Resource
    private WarframeMarketService marketService;
    /** 批量读取后台已发布的每日低价中位数。 */
    @Resource
    private WarframeRivenSharedCache sharedRivenCache;
    /** 多实例共用完整或部分已发布的成交摘要。 */
    @Resource
    private WarframeMarketRankingCache marketRankingCache;
    /** 本地共用已采纳的商品目录和紫卡排序输入。 */
    @Resource
    private WarframeCacheReader cacheReader;
    /** 市场统计按 UTC 日期分日。 */
    @Resource(name = "warframeClock")
    private Clock warframeClock;

    /** {@inheritDoc} 命令只读已发布数据，首次采样期间展示已经覆盖的商品。 */
    @Override
    public WarframeRankingVO ranking(WarframeRankingQuery query) {
        WarframeRankingCategory category = query.category();
        String platform = marketService.platform();
        boolean riven = category == WarframeRankingCategory.RIVEN;
        List<RankedItem> candidates;
        String notice;
        if (riven) {
            LocalDate round = sharedRivenCache.refreshDate();
            candidates = cacheReader.get(WarframeCacheNames.MARKET_STATISTICS,
                List.of(RANKING_CACHE_KEY, category, platform, round),
                () -> Optional.of(rivenRows(platform, round)).filter(CollUtil::isNotEmpty)).orElseGet(List::of);
            notice = "按 " + platform + " 平台统计各武器已发布的七日窗口，取窗口内低价挂牌日中位数的均值。";
        } else {
            List<MarketItem> products = marketCatalog().stream()
                .filter(item -> category.includes(item.category(), item.tags())).toList();
            Map<String, WarframeMarketPriceSampleDTO> prices = marketRankingCache.prices(platform,
                products.stream().map(MarketItem::slug).collect(Collectors.toSet()));
            LocalDate date = LocalDate.now(warframeClock.withZone(ZoneOffset.UTC));
            LocalDate oldestWindow = date.minusDays(MARKET_STALE_LIMIT.toDays());
            candidates = marketRows(products, prices, oldestWindow);
            long sampled = prices.values().stream().filter(price -> price.windowEnd() != null
                && !price.windowEnd().isBefore(oldestWindow)).count();
            LocalDate earliest = prices.values().stream().map(WarframeMarketPriceSampleDTO::windowEnd)
                .filter(Objects::nonNull).filter(day -> !day.isBefore(oldestWindow))
                .min(LocalDate::compareTo).orElse(null);
            notice = "Warframe Market " + platform + " 平台近七个完整 UTC 成交日的成交量加权均价。"
                + "可强化商品取满级，战甲和武器取整套，遗物取完整品质。已有统计 " + sampled + "/" + products.size() + " 件，有价 "
                + candidates.size() + " 件。"
                + (earliest != null && earliest.isBefore(date) ? " 部分统计采集于 " + earliest + " 至 " + date + "。" : "");
        }
        Comparator<RankedItem> order = Comparator.comparing(RankedItem::value);
        if (!query.ascending())
            order = order.reversed();
        List<RankedItem> sorted = candidates.stream().sorted(order.thenComparing(RankedItem::name)
            .thenComparing(RankedItem::key)).toList();
        int totalPages = Math.max(1, Math.ceilDiv(sorted.size(), PAGE_SIZE));
        int page = Math.clamp(query.page(), 1, totalPages);
        int offset = (page - 1) * PAGE_SIZE;
        List<EntryVO> entries = IntStream.range(offset, Math.min(offset + PAGE_SIZE, sorted.size())).mapToObj(index -> {
            RankedItem item = sorted.get(index);
            return new EntryVO(index + 1, item.name(), item.iconUrl(), platinum(item.value()), item.secondary());
        }).toList();
        if (entries.isEmpty())
            notice += " 当前没有可用价格。";
        return new WarframeRankingVO(category.label() + "价格排行", riven ? "七日参考价" : "七日成交均价",
            riven ? "本轮中位价" : "七日成交量", page, totalPages, entries, notice);
    }

    /** {@inheritDoc} 每日 UTC 零点留出刊发时间，同窗的零成交统计也可以复用。 */
    @Override
    public void refreshMarketPrices() throws InterruptedException {
        String platform = marketService.platform();
        RLock refreshLock = marketRankingCache.refreshLock(platform);
        refreshLock.lockInterruptibly();
        try {
            LocalDate windowEnd = warframeClock.instant().minus(MARKET_STATISTICS_PUBLICATION_DELAY)
                .atOffset(ZoneOffset.UTC).toLocalDate();
            collectPrices(platform, windowEnd);
        } finally {
            refreshLock.unlock();
        }
    }

    /** 读取目录与缓存的覆盖情况，再按最久未尝试顺序限速采集，边采边发布。 */
    private void collectPrices(String platform, LocalDate windowEnd) throws InterruptedException {
        List<MarketItem> products = marketCatalog();
        Map<String, WarframeMarketPriceSampleDTO> known = marketRankingCache.prices(platform,
            products.stream().map(MarketItem::slug).collect(Collectors.toSet()));
        List<MarketItem> pending = products.stream().filter(item -> {
            WarframeMarketPriceSampleDTO prior = known.get(item.slug());
            return prior == null || prior.windowEnd() == null || prior.windowEnd().isBefore(windowEnd);
        }).sorted(Comparator.comparing((MarketItem item) -> known.containsKey(item.slug())
            ? known.get(item.slug()).attemptedAt() : Instant.EPOCH).thenComparing(MarketItem::slug))
            .toList();
        int failures = 0;
        int consecutiveFailures = 0;
        int completed = 0;
        for (MarketItem item : pending) {
            if (completed + failures > 0)
                Thread.sleep(MARKET_REQUEST_SPACING);
            if (Thread.currentThread().isInterrupted())
                throw new InterruptedException("市场行情刷新已中断");
            Instant attemptedAt = warframeClock.instant();
            Optional<WarframeMarketStatisticsDTO> response = marketService.fetchRankingStatistics(item.slug());
            if (response.isPresent()) {
                marketRankingCache.publish(platform, item.slug(), sample(response.orElseThrow().days90(),
                    item.subtype(), item.maxRank(), attemptedAt, windowEnd));
                completed++;
                consecutiveFailures = 0;
            } else {
                marketRankingCache.publish(platform, item.slug(), new WarframeMarketPriceSampleDTO(attemptedAt, null, null, 0));
                failures++;
                if (++consecutiveFailures >= MAX_CONSECUTIVE_FAILURES)
                    break;
            }
        }
        if (!pending.isEmpty())
            log.info("市场价格采样完成 platform={} completed={} failures={}", platform, completed, failures);
    }

    /** 日期、强化等级和交易规格一致时，按每日成交量合并均价。 */
    static WarframeMarketPriceSampleDTO sample(List<MarketStatisticDTO> days, WarframeMarketRankingSubtype subtype,
        Integer maxRank, Instant attemptedAt, LocalDate windowEnd) {
        LocalDate firstDay = windowEnd.minusDays(MARKET_LOOKBACK_DAYS);
        String subtypeCode = subtype == null ? null : subtype.code();
        long volume = 0;
        BigDecimal total = BigDecimal.ZERO;
        for (MarketStatisticDTO day : days) {
            if (day.volume() == null || day.volume() <= 0 || day.weightedAverage() == null
                || day.weightedAverage().signum() <= 0 || !Objects.equals(maxRank, day.modRank())
                || !Objects.equals(subtypeCode, CharSequenceUtil.emptyToNull(day.subtype()))
                || CharSequenceUtil.isBlank(day.datetime()))
                continue;
            LocalDate utcDate;
            try {
                utcDate = OffsetDateTime.parse(day.datetime()).withOffsetSameInstant(ZoneOffset.UTC).toLocalDate();
            } catch (DateTimeParseException invalidDate) {
                continue;
            }
            if (utcDate.isBefore(firstDay) || !utcDate.isBefore(windowEnd))
                continue;
            volume += day.volume();
            total = total.add(day.weightedAverage().multiply(BigDecimal.valueOf(day.volume())));
        }
        BigDecimal price = volume == 0 ? null : total.divide(BigDecimal.valueOf(volume), 2, RoundingMode.HALF_UP);
        return new WarframeMarketPriceSampleDTO(attemptedAt, windowEnd, price, volume);
    }

    /** 目录标签用来分类，行情仍按市场 slug 逐项匹配。 */
    private List<MarketItem> marketCatalog() {
        return cacheReader.get(WarframeCacheNames.METADATA, CATALOG_CACHE_KEY, () -> {
            Map<String, MarketItem> bySlug = new LinkedHashMap<>();
            for (WarframeOfficialRecordReadDTO record : officialCatalog.records(WarframeOfficialDataDomain.MARKET_ITEM)) {
                if (!(record.data() instanceof OfficialMarketItemDTO item) || CharSequenceUtil.isBlank(item.getSlug()))
                    continue;
                Set<String> tags = Set.copyOf(CollUtil.emptyIfNull(item.getTags()));
                String name = CharSequenceUtil.firstNonBlank(record.localizedName(), record.officialName(), item.getSlug());
                WarframeRankingCategory category = WarframeRankingCategory.classify(tags);
                if (!category.acceptsQuote(tags))
                    continue;
                List<String> subtypes = CollUtil.emptyIfNull(item.getSubtypes());
                WarframeMarketRankingSubtype subtype = WarframeMarketRankingSubtype.standard(category, subtypes);
                Integer maxRank = item.getMaxRank() == null ? null : item.getMaxRank().intValueExact();
                bySlug.putIfAbsent(item.getSlug(), new MarketItem(item.getSlug(), name,
                    WarframeMarketItemMapper.adoptedIcon(item), category, tags, subtype, maxRank));
            }
            return Optional.of(List.copyOf(bySlug.values()));
        }).orElseGet(List::of);
    }

    /** 为可用的成交摘要补齐目录身份，失去时效的摘要不参与排序。 */
    private static List<RankedItem> marketRows(List<MarketItem> products, Map<String, WarframeMarketPriceSampleDTO> prices,
        LocalDate oldestWindow) {
        return products.stream().flatMap(item -> {
            WarframeMarketPriceSampleDTO price = prices.get(item.slug());
            if (price == null || price.price() == null || price.windowEnd().isBefore(oldestWindow))
                return Stream.empty();
            String displayName = item.subtype() == null ? item.name()
                : item.name() + "（" + item.subtype().label() + "）";
            return Stream.of(new RankedItem(item.slug(), displayName, item.iconUrl(), price.price(),
                Long.toString(price.volume())));
        }).toList();
    }

    /** 同一紫卡市场族只占一行，七日窗口外的旧缓存不混入行情。 */
    private List<RankedItem> rivenRows(String platform, LocalDate round) {
        Map<String, WarframeRivenWeaponDTO> weapons = new LinkedHashMap<>();
        weaponCatalog.families().stream().filter(family -> CharSequenceUtil.isNotBlank(family.marketSlug()))
            .filter(family -> CharSequenceUtil.isNotBlank(family.selected().nameEn()))
            .sorted(Comparator.comparing((WarframeRivenFamilyDTO family) ->
                !WarframeNameNormalizer.phrase(family.selected().nameEn())
                    .equals(WarframeNameNormalizer.phrase(family.marketSlug().replace('_', ' '))))
                .thenComparing(family -> family.selected().nameEn()))
            .forEach(family -> weapons.putIfAbsent(priceKey(platform, family.marketSlug()), family.selected()));
        Map<String, WarframeRivenPriceSummaryDTO> summaries = sharedRivenCache.priceSummaries(weapons.keySet());
        LocalDate start = round.minusDays(PRICE_HISTORY_DAYS - 1);
        return summaries.entrySet().stream().flatMap(entry -> {
            WarframeRivenPriceSummaryDTO summary = entry.getValue();
            if (summary.sevenDayAverage() == null || summary.windowEnd().isBefore(start) || summary.windowEnd().isAfter(round))
                return Stream.empty();
            WarframeRivenWeaponDTO weapon = weapons.get(entry.getKey());
            BigDecimal currentMedian = summary.windowEnd().equals(round) ? summary.latestMedian() : null;
            return Stream.of(new RankedItem(weapon.uniqueName(),
                CharSequenceUtil.blankToDefault(weapon.nameZh(), weapon.nameEn()), weapon.iconUrl(),
                summary.sevenDayAverage(), currentMedian == null ? null : platinum(currentMedian)));
        }).toList();
    }

    /** 价格字段带统一的市场交易单位。 */
    private static String platinum(BigDecimal value) {
        return value.stripTrailingZeros().toPlainString() + PLATINUM;
    }

    /** 已采纳的市场目录身份、标题、分类和槽位标签。 */
    private record MarketItem(String slug, String name, String iconUrl, WarframeRankingCategory category,
        Set<String> tags, WarframeMarketRankingSubtype subtype, Integer maxRank) {
    }

    /** 价格使用原始数值排序，第二列仅作为附带信息。 */
    private record RankedItem(String key, String name, String iconUrl, BigDecimal value, String secondary) {
    }
}
