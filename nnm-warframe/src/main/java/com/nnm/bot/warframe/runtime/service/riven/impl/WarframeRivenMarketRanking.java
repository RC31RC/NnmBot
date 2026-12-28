package com.nnm.bot.warframe.runtime.service.riven.impl;

import com.nnm.bot.warframe.runtime.pojo.dto.riven.WarframeRivenMarketListingDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.riven.WarframeRivenMarketSampleDTO;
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

import static com.nnm.bot.warframe.runtime.service.riven.impl.WarframeRivenMarketSampler.MIN_LISTINGS;

/** 用高价挂牌的支持度与同组报价给词条排序。 */
final class WarframeRivenMarketRanking {
    static final int DISPLAY_LIMIT = 5;
    /** 分差较大且覆盖不足时，只有充分的独立报价才能支持换位。 */
    static final double MAX_TAIL_SCORE_GAP = .12;
    static final double MIN_COMPARABLE_COVERAGE = .8;
    /** 不足五单的卡型仍贡献整体覆盖，但不能仅凭偶然搭配获得完整的卡型优势。 */
    private static final int MIN_LAYOUT_LISTINGS = 5;
    /** 低于选词线的挂牌只按原开方权重的一成补充支持率，不取得独立提名或报价投票资格。 */
    private static final double LOWER_PRICE_WEIGHT = .10;
    /** 同一正面组合的首份支持完整保留，其余挂牌按一半计入，兼顾组合广度与集中需求。 */
    private static final double REPEATED_PATTERN_WEIGHT = .5;
    private static final double BEST_LAYOUT_WEIGHT = .85;
    private static final double PAIR_WEIGHT = .10;
    /** 样本少的卡型向整体支持率收缩；单组价差也需要多组证据。 */
    private static final int PRIOR_SUPPORT = 6;

    private static final Comparator<StatScore> SCORE_ORDER = Comparator.comparingDouble(StatScore::score).reversed()
        .thenComparing(Comparator.comparingInt(StatScore::count).reversed()).thenComparing(StatScore::code);

    /** 此类型通过静态成员使用，无需创建实例。 */
    private WarframeRivenMarketRanking() {}

    /** 先收缩对争议搭配有依赖的小卡型加成，再按词条自身的正负分歧复核。 */
    static List<StatScore> positive(WarframeRivenMarketSampleDTO sample, Set<String> saleHints,
        double saleHintMaxWeight, Map<String, Double> factors) {
        List<StatScore> ranked = scorePositive(sample, saleHints, saleHintMaxWeight, layout -> true, factors.keySet());
        return adjustPositive(ranked, factors);
    }

    /**
     * 比较排除争议正面前后各词条的出现率。只有候选及对照均有足够挂牌时才计算相对降幅。 多个争议搭配取最大降幅，避免同一张卡被反复折算。
     */
    private static Map<String, Double> combinationDependence(List<WarframeRivenMarketListingDTO> base,
        Map<String, Support> support, Set<String> disputed) {
        Map<String, Double> dependence = new HashMap<>();
        for (String partner : disputed) {
            Map<String, Integer> independent = new HashMap<>();
            int outside = 0;
            for (WarframeRivenMarketListingDTO row : base) {
                if (row.positive().contains(partner))
                    continue;
                outside++;
                row.positive().forEach(code -> independent.merge(code, 1, Integer::sum));
            }
            if (outside < MIN_LISTINGS)
                continue;
            for (Map.Entry<String, Support> entry : support.entrySet()) {
                String code = entry.getKey();
                int count = entry.getValue().count;
                if (count < MIN_LISTINGS || partner.equals(code))
                    continue;
                double retained = (double)independent.getOrDefault(code, 0) * base.size() / (count * outside);
                if (retained < 1)
                    dependence.merge(code, 1 - retained, Math::max);
            }
        }
        return dependence;
    }

    /** 复核情境融合词条时，按同一门槛排除样本不足的卡型加成。 */
    static List<StatScore> positiveWithSupportedLayouts(WarframeRivenMarketSampleDTO sample, Set<String> saleHints,
        double saleHintMaxWeight) {
        Set<Integer> sparse = sparseLayouts(sample.listings());
        List<StatScore> ranked =
            scorePositive(sample, saleHints, saleHintMaxWeight, layout -> !sparse.contains(layout), Set.of());
        return adjustPositive(ranked, polarityFactors(sample.listings()));
    }

    /** 按正词条个数识别样本不足的卡型，挂牌数量不受报价权重影响。 */
    private static Set<Integer> sparseLayouts(List<WarframeRivenMarketListingDTO> base) {
        Map<Integer, Long> counts =
            base.stream().collect(Collectors.groupingBy(row -> row.positive().size(), Collectors.counting()));
        return counts.entrySet().stream().filter(entry -> entry.getValue() < MIN_LAYOUT_LISTINGS).map(Map.Entry::getKey)
            .collect(Collectors.toSet());
    }

    /** 用封顶报价、中位价和售卖参考计算正面分数。情境融合对照仅让样本充足的卡型参与竞争。 */
    private static List<StatScore> scorePositive(WarframeRivenMarketSampleDTO sample, Set<String> saleHints,
        double saleHintMaxWeight, IntPredicate eligibleLayout, Set<String> disputed) {
        List<WarframeRivenMarketListingDTO> base = sample.listings();
        if (base.isEmpty())
            return List.of();
        List<Double> prices = prices(base);
        double cap = WarframeRivenMarketPriceGroups.priceCap(prices);
        double middle = WarframeRivenMarketPriceGroups.medianSorted(prices);
        List<WarframeRivenMarketListingDTO> supplement =
            sample.allListings().stream().filter(row -> row.price() < sample.priceFloor()).toList();
        return rank(base, supplement, WarframeRivenMarketListingDTO::positive,
            row -> Math.sqrt(Math.min(row.price(), cap) / middle), cap, BEST_LAYOUT_WEIGHT, PAIR_WEIGHT, eligibleLayout,
            disputed, (code, count) -> saleHints.contains(code) ? saleHintMaxWeight * support(count) : 0);
    }

    /**
     * 当一种属性的负面本身在同配报价中反复获得溢价时，降低它作为通用正面的支持。 每张卡只有一个负面，按平均正面槽数换算出现机会。用实际负面样本数收缩折扣，避免少量高价卡决定排名。
     */
    static Map<String, Double> polarityFactors(List<WarframeRivenMarketListingDTO> base) {
        Map<String, Long> negatives = base.stream().flatMap(row -> row.negative().stream())
            .collect(Collectors.groupingBy(Function.identity(), Collectors.counting()));
        // 先按未加权的正负次数筛选，再核对同配报价。这样后续卡型加分不会反向决定分歧。
        Map<String,
            Long> disputed = base.stream().flatMap(row -> row.positive().stream())
                .filter(code -> negatives.getOrDefault(code, 0L) >= MIN_LISTINGS)
                .collect(Collectors.groupingBy(Function.identity(), Collectors.counting()));
        disputed.values().removeIf(count -> count < MIN_LISTINGS);
        if (disputed.isEmpty())
            return Map.of();

        WarframeRivenMarketPriceGroups negativePrices =
            new WarframeRivenMarketPriceGroups(WarframeRivenMarketPriceGroups.priceCap(prices(base)));
        base.forEach(row -> row.negative().forEach(code -> negativePrices.add(row, code)));
        List<Map<String, Double>> comparisons = negativePrices.representativePrices(Set.of());
        double slots = base.stream().mapToInt(row -> row.positive().size()).average().orElseThrow();
        Map<String, Double> factors = new HashMap<>();
        for (Map.Entry<String, Long> candidate : disputed.entrySet()) {
            String code = candidate.getKey();
            List<Double> offers = WarframeRivenMarketPriceGroups.positivePrices(base, code);
            List<Double> opposite = base.stream().filter(row -> row.negative().contains(code))
                .map(row -> (double)row.price()).sorted().toList();
            if (WarframeRivenMarketPriceGroups.medianSorted(opposite) < WarframeRivenMarketPriceGroups
                .medianSorted(offers))
                continue;
            // 先选最常见的另一种负面作对照，不能遍历所有替代项后挑出价差最大的那一种。
            double ratio = negatives.entrySet().stream()
                .filter(entry -> !entry.getKey().equals(code) && entry.getValue() >= MIN_LISTINGS)
                .min(Map.Entry.<String, Long>comparingByValue().reversed().thenComparing(Map.Entry.comparingByKey()))
                .flatMap(entry -> WarframeRivenMarketPriceGroups.confirmedAdvantage(code, entry.getKey(), comparisons))
                .map(comparison -> comparison.ratio()).orElse(0.0);
            if (ratio == 0)
                continue;
            int count = negatives.get(code).intValue();
            // 反向证据和正面挂牌使用相同的开方价格权重，达到同等强度后不再扩大折扣。
            double overlap = Math.min(1, slots * count * Math.sqrt(ratio) / candidate.getValue());
            factors.put(code, 1 - overlap * support(count));
        }
        return Map.copyOf(factors);
    }

    /** 保留挂牌原始次数，只有正负双向证据达标的属性才调整正面排序分。 */
    private static List<StatScore> adjustPositive(List<StatScore> ranked, Map<String, Double> factors) {
        if (factors.isEmpty())
            return ranked;
        return ranked.stream()
            .map(
                stat -> new StatScore(stat.code(), stat.score() * factors.getOrDefault(stat.code(), 1.0), stat.count()))
            .sorted(SCORE_ORDER).toList();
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
        // 每组总权重为 1 + (单数 - 1) × 重复权重。组内均分，避免挂牌顺序决定哪个负面取得首份权重。
        // 同配比价仍使用原始报价，不改变正面分歧判定或跨日采样计数。
        Map<Set<String>, Integer> patternCounts = new HashMap<>();
        base.forEach(row -> patternCounts.merge(row.positive(), 1, Integer::sum));
        return rank(base, List.of(), WarframeRivenMarketListingDTO::negative,
            row -> REPEATED_PATTERN_WEIGHT + (1 - REPEATED_PATTERN_WEIGHT) / patternCounts.get(row.positive()),
            WarframeRivenMarketPriceGroups.priceCap(prices(base)), layoutWeight, priceWeight, layout -> true, Set.of(),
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
     * @param supplement 只补充权重的较低价正面挂牌，负面榜传空集合
     * @param stats 属性集合
     * @param listingWeight 挂单权重
     * @param cap 上限
     * @param bestLayoutWeight {@code best}版式权重
     * @param pairWeight {@code pair}权重
     * @param eligibleLayout 允许竞争最佳支持率的卡型
     * @param disputed 需要复核搭配依赖的争议正面，负面榜和情境融合对照传空集合
     * @param referenceBonus 引用加成
     * @return 匹配到的属性分数列表
     */
    private static List<StatScore> rank(List<WarframeRivenMarketListingDTO> base,
        List<WarframeRivenMarketListingDTO> supplement, Function<WarframeRivenMarketListingDTO, Set<String>> stats,
        ToDoubleFunction<WarframeRivenMarketListingDTO> listingWeight, double cap, double bestLayoutWeight,
        double pairWeight, IntPredicate eligibleLayout, Set<String> disputed,
        ToDoubleBiFunction<String, Integer> referenceBonus) {
        Map<Integer, Double> layoutWeight = new HashMap<>();
        Map<String, Support> support = new HashMap<>();
        WarframeRivenMarketPriceGroups pairs = new WarframeRivenMarketPriceGroups(cap);
        for (WarframeRivenMarketListingDTO row : base) {
            double weight = listingWeight.applyAsDouble(row);
            int layout = row.positive().size();
            layoutWeight.merge(layout, weight, Double::sum);
            for (String code : stats.apply(row)) {
                Support stat = support.computeIfAbsent(code, ignored -> new Support());
                stat.count++;
                stat.addWeight(layout, weight);
                pairs.add(row, code);
            }
        }
        // 先确定高价候选和独立报价，再补充低价分子、分母。原始单数仍用于小样本保护与跨日计票。
        // 低价区独有的卡型仅参与整体支持率，不能自行取得最佳卡型资格。
        Set<Integer> primaryLayouts = Set.copyOf(layoutWeight.keySet());
        for (WarframeRivenMarketListingDTO row : supplement) {
            double weight = LOWER_PRICE_WEIGHT * listingWeight.applyAsDouble(row);
            int layout = row.positive().size();
            layoutWeight.merge(layout, weight, Double::sum);
            for (String code : stats.apply(row)) {
                Support stat = support.get(code);
                if (stat != null)
                    stat.addWeight(layout, weight);
            }
        }
        Map<String, List<Double>> premiums = premiums(pairs.representativePrices(Set.of()));
        Set<Integer> sparse = disputed.isEmpty() ? Set.of() : sparseLayouts(base);
        Map<String, Double> dependence = sparse.isEmpty() ? Map.of() : combinationDependence(base, support, disputed);
        double totalWeight = layoutWeight.values().stream().mapToDouble(Double::doubleValue).sum();
        return support.entrySet().stream().map(entry -> {
            String code = entry.getKey();
            Support stat = entry.getValue();
            double pooled = stat.weight / totalWeight;
            double discount = dependence.getOrDefault(code, 0.0);
            double best = layoutWeight.entrySet().stream()
                .filter(layout -> primaryLayouts.contains(layout.getKey()) && eligibleLayout.test(layout.getKey()))
                .mapToDouble(layout -> {
                    int size = layout.getKey();
                    double rate = (stat.layouts.getOrDefault(size, 0.0) + PRIOR_SUPPORT * pooled)
                        / (layout.getValue() + PRIOR_SUPPORT);
                    // 只收回稀少卡型高于整体支持率的部分，保留所有挂牌的基础贡献。
                    if (discount > 0 && rate > pooled && sparse.contains(size))
                        return rate - (rate - pooled) * discount;
                    return rate;
                }).max().orElse(pooled);
            List<Double> differences = premiums.getOrDefault(code, List.of());
            double premium =
                differences.stream().mapToDouble(Double::doubleValue).sum() / (PRIOR_SUPPORT + differences.size());
            double score = pooled + bestLayoutWeight * (best - pooled) + pairWeight * premium
                + referenceBonus.applyAsDouble(code, stat.count);
            return new StatScore(code, score, stat.count);
        }).sorted(SCORE_ORDER).toList();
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

    /** 选词样本的真实次数和按卡型累计的价格权重。 */
    private static final class Support {
        private final Map<Integer, Double> layouts = new HashMap<>();
        private double weight;
        private int count;

        /** 更新整体及同卡型的支持量，计数由上层按挂牌所属价格区间处理。 */
        private void addWeight(int layout, double contribution) {
            weight += contribution;
            layouts.merge(layout, contribution, Double::sum);
        }
    }
}
