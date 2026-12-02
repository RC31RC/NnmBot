package com.nnm.bot.warframe.runtime.service.riven.impl;

import cn.hutool.core.text.CharSequenceUtil;
import com.nnm.bot.common.error.BusinessException;
import com.nnm.bot.common.error.SystemException;
import com.nnm.bot.warframe.runtime.cache.WarframeRivenMarketCache;
import com.nnm.bot.warframe.runtime.config.riven.WarframeRivenMarketProperties;
import com.nnm.bot.warframe.runtime.pojo.dto.riven.WarframeRivenMarketSampleDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.riven.WarframeRivenMarketSampleDTO.ListingDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.riven.WarframeRivenMarketWindowsDTO;
import com.nnm.bot.warframe.runtime.pojo.query.riven.WarframeRivenInsightsQuery;
import com.nnm.bot.warframe.runtime.pojo.vo.riven.WarframeRivenInsightsVO.HotStatVO;
import com.nnm.bot.warframe.runtime.pojo.vo.riven.WarframeRivenInsightsVO.MarketVO;
import com.nnm.bot.warframe.runtime.service.market.WarframeMarketService;
import jakarta.annotation.Resource;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

/** 在平台和卡型内比较挂牌。高价出现率与同组换一词条的价差各自保留证据。 */
@Component
@Slf4j
class WarframeRivenMarketAnalysis {
    private static final int HIGH_PER_PLATFORM = 50;
    private static final int MIN_MATCHED_GROUPS = 3;
    private static final int PREMIUM_SHRINK_GROUPS = 6;
    /** 平台数及跨实例共享的有效期限制市场请求量。 */
    @Resource
    private WarframeRivenMarketProperties properties;
    @Resource
    private WarframeMarketService marketService;
    @Resource
    private WarframeRivenMarketCache cache;

    MarketVO analyze(WarframeRivenInsightsQuery card, Map<String, String> names) {
        if (!card.hasLayout() || CharSequenceUtil.isBlank(card.marketSlug()))
            return empty("市场榜样本按 2 正 1 负或 3 正 1 负统计");
        String slug = card.marketSlug();
        Optional<MarketBoards> loaded =
            cache.get("rank-boards:v1:" + String.join(",", properties.getPlatforms()) + ":" + slug, MarketBoards.class,
                data -> data.two().upstreamCount() == 0 && data.three().upstreamCount() == 0 ? Duration.ofMinutes(2)
                    : properties.getSampleTtl(),
                () -> {
                    WarframeRivenMarketWindowsDTO snapshots = fetch(slug);
                    return new MarketBoards(rank(snapshots, 2, Map.of()), rank(snapshots, 3, Map.of()));
                });
        if (loaded.isEmpty())
            return empty("挂牌样本正在采集或暂不可用");
        MarketVO board = card.positive().size() == 2 ? loaded.get().two() : loaded.get().three();
        return new MarketVO(board.platforms(), board.observedAt(), board.sampleSize(), board.upstreamCount(),
            localize(board.positive(), names), localize(board.negative(), names), board.notice());
    }

    private static List<HotStatVO> localize(List<HotStatVO> rows, Map<String, String> names) {
        return rows.stream()
            .map(row -> new HotStatVO(row.code(), names.getOrDefault(row.code(), row.code()), row.count(),
                row.sharePercent(), row.weightedSharePercent(), row.premiumPlatinum(), row.matchedGroups(),
                row.score()))
            .toList();
    }

    private WarframeRivenMarketWindowsDTO fetch(String slug) {
        List<WarframeRivenMarketSampleDTO> high = new ArrayList<>();
        List<WarframeRivenMarketSampleDTO> low = new ArrayList<>();
        for (String platform : properties.getPlatforms()) {
            read(slug, platform, true).ifPresent(high::add);
            read(slug, platform, false).ifPresent(low::add);
        }
        return new WarframeRivenMarketWindowsDTO(high, low);
    }

    private Optional<WarframeRivenMarketSampleDTO> read(String slug, String platform, boolean high) {
        try {
            return marketService.rivenSample(slug, platform, high);
        } catch (BusinessException | SystemException failure) {
            log.debug("紫卡市场样本不可用，platform={}, high={}, cause={}", platform, high, failure.getClass().getSimpleName());
            return Optional.empty();
        }
    }

    static MarketVO rank(WarframeRivenMarketWindowsDTO windows, int positiveCount, Map<String, String> names) {
        Set<String> seen = new HashSet<>();
        List<List<ListingDTO>> groups = new ArrayList<>();
        Map<String, List<ListingDTO>> pairedSources = new LinkedHashMap<>();
        List<String> platforms = new ArrayList<>();
        for (WarframeRivenMarketSampleDTO high : windows.high()) {
            List<ListingDTO> allHigh = unique(high.listings(), positiveCount, seen);
            List<ListingDTO> top = allHigh.stream().sorted(Comparator.comparingInt(ListingDTO::price).reversed())
                .limit(HIGH_PER_PLATFORM).toList();
            if (!top.isEmpty()) {
                groups.add(top);
                platforms.add(high.platform());
            }
            pairedSources.put(high.platform(), new ArrayList<>(allHigh));
        }
        for (WarframeRivenMarketSampleDTO low : windows.low()) {
            pairedSources.computeIfAbsent(low.platform(), ignored -> new ArrayList<>())
                .addAll(unique(low.listings(), positiveCount, seen));
        }
        int size = groups.stream().mapToInt(List::size).sum();
        int upstream = windows.high().stream().mapToInt(WarframeRivenMarketSampleDTO::upstreamCount).sum();
        Instant asOf =
            windows.high().stream().map(WarframeRivenMarketSampleDTO::observedAt).min(Instant::compareTo).orElse(null);
        return new MarketVO(platforms, asOf, size, upstream,
            ranking(groups, pairedSources, ListingDTO::positives, names),
            ranking(groups, pairedSources, ListingDTO::negatives, names),
            size == 0 ? "所选卡型暂无符合条件的高价在线挂单" : "高低价窗口为挂牌抽样。价差只比较同平台同组内换一个词条的挂单");
    }

    private static List<ListingDTO> unique(List<ListingDTO> source, int positives, Set<String> seen) {
        return source.stream()
            .filter(row -> row.positives().size() == positives && row.negatives().size() == 1 && seen.add(row.id()))
            .toList();
    }

    private static List<HotStatVO> ranking(List<List<ListingDTO>> platformSamples,
        Map<String, List<ListingDTO>> pairedSources, Function<ListingDTO, Set<String>> codes,
        Map<String, String> names) {
        Map<String, Integer> counts = new HashMap<>();
        Map<String, Double> raw = new HashMap<>();
        Map<String, Double> weighted = new HashMap<>();
        double allSupport = 0;
        for (List<ListingDTO> platform : platformSamples) {
            List<Integer> prices = platform.stream().map(ListingDTO::price).sorted().toList();
            List<Double> tiers =
                List.of(quantile(prices, .2), quantile(prices, .4), quantile(prices, .6), quantile(prices, .8));
            int totalWeight = platform.stream().mapToInt(row -> weight(row.price(), tiers)).sum();
            double support = Math.sqrt(platform.size());
            allSupport += support;
            for (ListingDTO row : platform) {
                for (String code : codes.apply(row)) {
                    counts.merge(code, 1, Integer::sum);
                    raw.merge(code, 100 * support / platform.size(), Double::sum);
                    weighted.merge(code, 100 * support * weight(row.price(), tiers) / totalWeight, Double::sum);
                }
            }
        }
        double denominator = allSupport;
        Map<String, List<Premium>> premiums = new HashMap<>();
        for (List<ListingDTO> rows : pairedSources.values()) {
            collectDifferences(rows, codes, premiums);
        }
        return counts.keySet().stream().map(code -> {
            double rate = raw.get(code) / denominator;
            double weightedRate = weighted.get(code) / denominator;
            List<Premium> evidence = premiums.getOrDefault(code, List.of());
            Double platinum =
                evidence.size() < MIN_MATCHED_GROUPS ? null : median(evidence.stream().map(Premium::platinum).toList());
            double priceSignal = platinum == null ? 0
                : Math.clamp(median(evidence.stream().map(Premium::relative).toList()) * 100, -30, 30) * evidence.size()
                    / (evidence.size() + PREMIUM_SHRINK_GROUPS);
            double score = .55 * weightedRate + .20 * rate + .25 * priceSignal;
            return new HotStatVO(code, names.getOrDefault(code, code), counts.get(code), rate, weightedRate, platinum,
                evidence.size(), score);
        }).sorted(Comparator.comparingDouble(HotStatVO::score).reversed()
            .thenComparing(Comparator.comparingInt(HotStatVO::count).reversed()).thenComparing(HotStatVO::code))
            .limit(WarframeRivenStatRankings.DISPLAY_LIMIT).toList();
    }

    /** 同组中按词条先取每种候选的中位价，避免单张挂牌或配对数量重复放大权重。 */
    private static void collectDifferences(List<ListingDTO> rows, Function<ListingDTO, Set<String>> codes,
        Map<String, List<Premium>> result) {
        Map<PairKey, Map<String, List<Double>>> cohorts = new HashMap<>();
        for (ListingDTO row : rows) {
            if (row.rank() == null || row.rerolls() == null || row.rerolls() < 0)
                continue;
            for (String code : codes.apply(row)) {
                Set<String> positives = new HashSet<>(row.positives());
                Set<String> negatives = new HashSet<>(row.negatives());
                positives.remove(code);
                negatives.remove(code);
                PairKey key = new PairKey(positives, negatives, row.rank(), row.rerolls() == 0);
                cohorts.computeIfAbsent(key, ignored -> new HashMap<>())
                    .computeIfAbsent(code, ignored -> new ArrayList<>()).add((double)row.price());
            }
        }
        for (Map<String, List<Double>> group : cohorts.values()) {
            if (group.size() < 2)
                continue;
            Map<String, Double> byCode = new HashMap<>();
            group.forEach((code, prices) -> byCode.put(code, median(prices)));
            byCode.forEach((code, price) -> {
                double other = median(byCode.entrySet().stream().filter(row -> !row.getKey().equals(code))
                    .map(Map.Entry::getValue).toList());
                result.computeIfAbsent(code, ignored -> new ArrayList<>())
                    .add(new Premium(price - other, price / other - 1));
            });
        }
    }

    private static int weight(int price, List<Double> tiers) {
        return 1 + (int)tiers.stream().filter(cutoff -> price > cutoff).count();
    }

    private static double quantile(List<Integer> prices, double fraction) {
        double index = (prices.size() - 1) * fraction;
        int left = (int)index;
        return prices.get(left)
            + (prices.get(Math.min(left + 1, prices.size() - 1)) - (double)prices.get(left)) * (index - left);
    }

    private static double median(List<Double> values) {
        List<Double> sorted = values.stream().sorted().toList();
        int middle = sorted.size() / 2;
        return sorted.size() % 2 == 0 ? (sorted.get(middle - 1) + sorted.get(middle)) / 2 : sorted.get(middle);
    }

    private static MarketVO empty(String notice) {
        return new MarketVO(List.of(), null, 0, 0, List.of(), List.of(), notice);
    }

    /** Redis 仅保存两份计算后的排行榜，原始挂单留在当次计算过程。 */
    private record MarketBoards(MarketVO two, MarketVO three) {
    }

    private record PairKey(Set<String> positives, Set<String> negatives, int rank, boolean unrolled) {
    }

    private record Premium(double platinum, double relative) {
    }
}
