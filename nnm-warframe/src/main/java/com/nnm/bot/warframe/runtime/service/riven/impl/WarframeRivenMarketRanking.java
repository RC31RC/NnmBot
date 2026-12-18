package com.nnm.bot.warframe.runtime.service.riven.impl;

import com.nnm.bot.warframe.runtime.pojo.dto.riven.WarframeRivenMarketListingDTO;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.function.IntPredicate;
import java.util.function.ToDoubleBiFunction;
import java.util.function.ToDoubleFunction;
import java.util.stream.Collectors;

import static com.nnm.bot.warframe.runtime.constant.WarframeRivenAnalysisConstants.MAX_POSITIVE_STATS;
import static com.nnm.bot.warframe.runtime.service.riven.impl.WarframeRivenMarketSampler.MIN_LISTINGS;

/** 用高价挂牌的支持度与同组报价给词条排序。 */
final class WarframeRivenMarketRanking {
    static final int DISPLAY_LIMIT = 5;
    private static final double BEST_LAYOUT_WEIGHT = .85;
    private static final double PAIR_WEIGHT = .10;
    /** 样本少的卡型向整体支持率收缩；单组价差也需要多组证据。 */
    private static final int PRIOR_SUPPORT = 6;

    /** 此类型通过静态成员使用，无需创建实例。 */
    private WarframeRivenMarketRanking() {}

    /**
     * 从价格筛选前的三正一负挂牌中确认唯一最常见的组合，并按词条共同出现的强度排列。
     *
     * @param listings 合并去重后的有效挂牌
     * @return 最常见组合的三个词条，样本不足或并列时为空
     */
    static List<String> recurrentPositiveCombination(List<WarframeRivenMarketListingDTO> listings) {
        List<WarframeRivenMarketListingDTO> fullCards = listings.stream()
            .filter(row -> row.positive().size() == MAX_POSITIVE_STATS && row.negative().size() == 1).toList();
        List<List<WarframeRivenMarketListingDTO>> combinations =
            fullCards.stream().collect(Collectors.groupingBy(WarframeRivenMarketListingDTO::positive)).values().stream()
                .sorted(Comparator.<List<WarframeRivenMarketListingDTO>>comparingInt(List::size).reversed()).toList();
        if (combinations.isEmpty())
            return List.of();
        List<WarframeRivenMarketListingDTO> leading = combinations.getFirst();
        if (leading.size() < MIN_LISTINGS || (combinations.size() > 1 && leading.size() == combinations.get(1).size())
            || leading.stream().map(WarframeRivenMarketListingDTO::negative).distinct().limit(2).count() < 2)
            return List.of();

        List<String> codes = leading.getFirst().positive().stream().sorted().toList();
        Map<String, Long> support = codes.stream().collect(Collectors.toMap(Function.identity(),
            code -> fullCards.stream().filter(row -> row.positive().contains(code)).count()));
        List<List<String>> pairs = List.of(List.of(codes.get(0), codes.get(1)), List.of(codes.get(0), codes.get(2)),
            List.of(codes.get(1), codes.get(2)));
        // 共现率相对各自的普及度，避免通用词条仅凭总出现次数盖过最能代表该组合的一对。
        List<String> strongestPair = pairs.stream().max(Comparator.comparingDouble(pair -> {
            long together = fullCards.stream().filter(row -> row.positive().containsAll(pair)).count();
            return (double)together / (support.get(pair.getFirst()) * support.get(pair.getLast()));
        })).orElseThrow();
        List<String> ordered = new ArrayList<>(strongestPair.stream()
            .sorted(Comparator.<String>comparingLong(support::get).reversed().thenComparing(Comparator.naturalOrder()))
            .toList());
        codes.stream().filter(code -> !strongestPair.contains(code)).forEach(ordered::add);
        return List.copyOf(ordered);
    }

    /**
     * 返回符合当前条件的正面集合。
     *
     * @param base 基准
     * @param saleHints 销售辅助提示
     * @param saleHintMaxWeight 销售{@code Hint}最大权重
     * @return 匹配到的属性分数列表
     */
    static List<StatScore> positive(List<WarframeRivenMarketListingDTO> base, Set<String> saleHints,
        double saleHintMaxWeight) {
        return positive(base, saleHints, saleHintMaxWeight, layout -> true);
    }

    /** 用原权重核对小样本卡型的单独加成，所有挂牌仍计入整体支持度及同配价差。 */
    static List<StatScore> positiveWithSupportedLayouts(List<WarframeRivenMarketListingDTO> base, Set<String> saleHints,
        double saleHintMaxWeight, int minimumListings) {
        Map<Integer, Integer> layoutCounts = new HashMap<>();
        base.forEach(row -> layoutCounts.merge(row.positive().size(), 1, Integer::sum));
        return positive(base, saleHints, saleHintMaxWeight,
            layout -> layoutCounts.getOrDefault(layout, 0) >= minimumListings);
    }

    /**
     * 返回符合当前条件的正面集合。
     *
     * @param base 基准
     * @param saleHints 销售辅助提示
     * @param saleHintMaxWeight 销售{@code Hint}最大权重
     * @param eligibleLayout 符合条件版式
     * @return 匹配到的属性分数列表
     */
    private static List<StatScore> positive(List<WarframeRivenMarketListingDTO> base, Set<String> saleHints,
        double saleHintMaxWeight, IntPredicate eligibleLayout) {
        if (base.isEmpty())
            return List.of();
        List<Double> prices = prices(base);
        double cap = WarframeRivenMarketPriceGroups.priceCap(prices);
        double middle = WarframeRivenMarketPriceGroups.medianSorted(prices);
        return rank(base, WarframeRivenMarketListingDTO::positive,
            row -> Math.sqrt(Math.min(row.price(), cap) / middle), cap, BEST_LAYOUT_WEIGHT, PAIR_WEIGHT, eligibleLayout,
            (code, count) -> saleHints.contains(code) ? saleHintMaxWeight * support(count) : 0);
    }

    /**
     * 返回符合当前条件的负面集合。
     *
     * @param base 基准
     * @param tiers {@code tiers}
     * @param layoutWeight 版式权重
     * @param priceWeight 价格权重
     * @param lensWeight RivenLens权重
     * @return 匹配到的属性分数列表
     */
    static List<StatScore> negative(List<WarframeRivenMarketListingDTO> base, Map<String, Integer> tiers,
        double layoutWeight, double priceWeight, double lensWeight) {
        if (base.isEmpty())
            return List.of();
        // 每套正词条贡献一份支持度，报价只在整套正词条相同时比较。
        Map<Set<String>, Integer> patternCounts = new HashMap<>();
        base.forEach(row -> patternCounts.merge(row.positive(), 1, Integer::sum));
        return rank(base, WarframeRivenMarketListingDTO::negative, row -> 1.0 / patternCounts.get(row.positive()),
            WarframeRivenMarketPriceGroups.priceCap(prices(base)), layoutWeight, priceWeight, layout -> true,
            (code, count) -> lensWeight * tiers.getOrDefault(code, 0) / 2 * support(count));
    }

    /**
     * 提取参与热门词条价格统计的订单报价。
     *
     * @param base 基准
     * @return 匹配到的{@code Double}列表
     */
    private static List<Double> prices(List<WarframeRivenMarketListingDTO> base) {
        return base.stream().map(row -> (double)row.price()).sorted().toList();
    }

    /**
     * 提供参与计算的支持度。
     *
     * @param count 数量
     * @return 参与计算的支持度
     */
    private static double support(int count) {
        return (double)count / (count + PRIOR_SUPPORT);
    }

    /**
     * 返回符合当前条件的排名集合。
     *
     * @param base 基准
     * @param stats 属性集合
     * @param listingWeight 挂单权重
     * @param cap 上限
     * @param bestLayoutWeight {@code best}版式权重
     * @param pairWeight {@code pair}权重
     * @param eligibleLayout 符合条件版式
     * @param referenceBonus 引用加成
     * @return 匹配到的属性分数列表
     */
    private static List<StatScore> rank(List<WarframeRivenMarketListingDTO> base,
        Function<WarframeRivenMarketListingDTO, Set<String>> stats,
        ToDoubleFunction<WarframeRivenMarketListingDTO> listingWeight, double cap, double bestLayoutWeight,
        double pairWeight, IntPredicate eligibleLayout, ToDoubleBiFunction<String, Integer> referenceBonus) {
        Map<Integer, Double> layoutWeight = new HashMap<>();
        Map<String, Support> support = new HashMap<>();
        WarframeRivenMarketPriceGroups pairs = new WarframeRivenMarketPriceGroups(cap);
        for (WarframeRivenMarketListingDTO warframeRivenMarketListing : base) {
            double weight = listingWeight.applyAsDouble(warframeRivenMarketListing);
            int layout = warframeRivenMarketListing.positive().size();
            layoutWeight.merge(layout, weight, Double::sum);
            for (String code : stats.apply(warframeRivenMarketListing)) {
                Support stat = support.computeIfAbsent(code, ignored -> new Support());
                stat.count++;
                stat.weight += weight;
                stat.layouts.merge(layout, weight, Double::sum);
                pairs.add(warframeRivenMarketListing, code);
            }
        }
        Map<String, List<Double>> premiums = premiums(pairs.representativePrices());
        double totalWeight = layoutWeight.values().stream().mapToDouble(Double::doubleValue).sum();
        return support.entrySet().stream().map(entry -> {
            String code = entry.getKey();
            Support stat = entry.getValue();
            double pooled = stat.weight / totalWeight;
            double best = layoutWeight.entrySet().stream().filter(layout -> eligibleLayout.test(layout.getKey()))
                .mapToDouble(layout -> (stat.layouts.getOrDefault(layout.getKey(), 0.0) + PRIOR_SUPPORT * pooled)
                    / (layout.getValue() + PRIOR_SUPPORT))
                .max().orElse(pooled);
            List<Double> differences = premiums.getOrDefault(code, List.of());
            double premium =
                differences.stream().mapToDouble(Double::doubleValue).sum() / (PRIOR_SUPPORT + differences.size());
            double score = pooled + bestLayoutWeight * (best - pooled) + pairWeight * premium
                + referenceBonus.applyAsDouble(code, stat.count);
            return new StatScore(code, score, stat.count);
        }).sorted(Comparator.comparingDouble(StatScore::score).reversed()
            .thenComparing(Comparator.comparingInt(StatScore::count).reversed()).thenComparing(StatScore::code))
            .toList();
    }

    /**
     * 返回{@code premiums}。
     *
     * @param groups 群组集合
     * @return 按键组织的列表映射
     */
    private static Map<String, List<Double>> premiums(List<Map<String, Double>> groups) {
        Map<String, List<Double>> result = new HashMap<>();
        for (Map<String, Double> medians : groups) {
            medians.forEach((code, price) -> {
                List<Double> alternatives = medians.entrySet().stream().filter(e -> !code.equals(e.getKey()))
                    .map(Map.Entry::getValue).sorted().toList();
                double alternative = WarframeRivenMarketPriceGroups.medianSorted(alternatives);
                double premium = WarframeRivenMarketPriceGroups.premium(price, alternative);
                result.computeIfAbsent(code, ignored -> new ArrayList<>()).add(premium);
            });
        }
        return result;
    }

    /** 候选词条的综合分数和底榜样本数。 */
    record StatScore(String code, double score, int count) {
    }

    private static final class Support {
        private final Map<Integer, Double> layouts = new HashMap<>();
        private double weight;
        private int count;
    }
}
