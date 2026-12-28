package com.nnm.bot.warframe.runtime.service.riven.impl;

import com.nnm.bot.warframe.runtime.pojo.dto.riven.WarframeRivenMarketListingDTO;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.Set;

/** 将其余正负词条完全一致的挂牌放在同一组，用中位数代表每种替换词条的报价。 */
final class WarframeRivenMarketPriceGroups {
    private static final double MAX_LOG_PREMIUM = .4;
    private static final int MIN_MATCHED_GROUPS = 3;
    private static final double MIN_PRICE_RATIO = 1.08;

    private final double cap;
    private final Map<PairKey, Map<String, List<Double>>> groups = new HashMap<>();

    /**
     * 初始化Warframe紫卡市场价格群组集合持有的状态与依赖。
     *
     * @param cap 上限
     */
    WarframeRivenMarketPriceGroups(double cap) {
        this.cap = cap;
    }

    /** 返回同一价格区间中含目标正词条的升序报价。 */
    static List<Double> positivePrices(List<WarframeRivenMarketListingDTO> listings, String code) {
        return listings.stream().filter(row -> row.positive().contains(code)).map(row -> (double)row.price()).sorted()
            .toList();
    }

    /** 从非空样本为每个正词条建立同配报价组，封住少量异常高价。 */
    static WarframeRivenMarketPriceGroups forPositiveListings(List<WarframeRivenMarketListingDTO> listings) {
        List<Double> prices = listings.stream().map(row -> (double)row.price()).sorted().toList();
        WarframeRivenMarketPriceGroups warframeRivenMarketPriceGroups =
            new WarframeRivenMarketPriceGroups(priceCap(prices));
        listings.forEach(row -> row.positive().forEach(code -> warframeRivenMarketPriceGroups.add(row, code)));
        return warframeRivenMarketPriceGroups;
    }

    /**
     * 处理{@code add}相关状态。
     *
     * @param warframeRivenMarketListing Warframe紫卡市场挂单
     * @param code 协议或业务定义中的编码
     */
    void add(WarframeRivenMarketListingDTO warframeRivenMarketListing, String code) {
        Set<String> positive = new HashSet<>(warframeRivenMarketListing.positive());
        Set<String> negative = new HashSet<>(warframeRivenMarketListing.negative());
        positive.remove(code);
        negative.remove(code);
        PairKey key = new PairKey(positive, negative);
        groups.computeIfAbsent(key, ignored -> new HashMap<>()).computeIfAbsent(code, ignored -> new ArrayList<>())
            .add(Math.min(warframeRivenMarketListing.price(), cap));
    }

    /**
     * 每组至少有两种报价。用于正面换位时，排除其余共同正词条中包含争议搭配的组。 分组键已经移除被比较的词条，因此不会误删该词条自身作为候选的对照。
     */
    List<Map<String, Double>> representativePrices(Set<String> disputedPartners) {
        return groups.entrySet().stream().filter(
            entry -> entry.getValue().size() >= 2 && Collections.disjoint(entry.getKey().positive(), disputedPartners))
            .map(entry -> {
                Map<String, List<Double>> group = entry.getValue();
                Map<String, Double> medians = new HashMap<>();
                group.forEach((code, values) -> medians.put(code, medianSorted(values.stream().sorted().toList())));
                return medians;
            }).toList();
    }

    /** 计算出现过该词条的独立搭配数，同配的重复挂单只计一次。 */
    int quotedCombinations(String code) {
        return (int)groups.values().stream().filter(group -> group.containsKey(code)).count();
    }

    /** 只有足够多的独立同配组在价格上同向，才确认候选的报价优势。 */
    static Optional<PriceComparison> confirmedAdvantage(String candidate, String incumbent,
        List<Map<String, Double>> groups) {
        List<Double> ratios =
            groups.stream().filter(group -> group.containsKey(candidate) && group.containsKey(incumbent))
                .map(group -> group.get(candidate) / group.get(incumbent)).sorted().toList();
        if (ratios.size() < MIN_MATCHED_GROUPS)
            return Optional.empty();
        int wins = (int)ratios.stream().filter(ratio -> ratio > 1).count();
        double ratio = medianSorted(ratios);
        if (wins * 3 < ratios.size() * 2L || ratio < MIN_PRICE_RATIO)
            return Optional.empty();
        return Optional.of(new PriceComparison(ratio, wins, ratios.size()));
    }

    /** 按完全相同的正负背景核对多张报价，取各组相对替代词条的中位溢价。 */
    OptionalDouble corroboratedPremium(String code, int minimumOffers, int minimumAlternatives) {
        List<Double> premiums = groups.values().stream().filter(
            group -> group.size() > minimumAlternatives && group.getOrDefault(code, List.of()).size() >= minimumOffers)
            .map(group -> {
                double offer = medianSorted(group.get(code).stream().sorted().toList());
                List<Double> alternatives = group.entrySet().stream().filter(entry -> !entry.getKey().equals(code))
                    .map(entry -> medianSorted(entry.getValue().stream().sorted().toList())).sorted().toList();
                return offer / medianSorted(alternatives) - 1;
            }).sorted().toList();
        return premiums.isEmpty() ? OptionalDouble.empty() : OptionalDouble.of(medianSorted(premiums));
    }

    /**
     * 计算或读取价格上限。
     *
     * @param ascending {@code ascending}
     * @return 价格上限
     */
    static double priceCap(List<Double> ascending) {
        return ascending.get((int)((ascending.size() - 1) * .9));
    }

    /**
     * 计算或读取{@code premium}。
     *
     * @param offer {@code offer}
     * @param alternative {@code alternative}
     * @return {@code premium}
     */
    static double premium(double offer, double alternative) {
        return Math.clamp(Math.log(offer / alternative), -MAX_LOG_PREMIUM, MAX_LOG_PREMIUM);
    }

    /**
     * 计算或读取{@code medianSorted}。
     *
     * @param values 值集合
     * @return {@code medianSorted}
     */
    static double medianSorted(List<Double> values) {
        int middle = values.size() / 2;
        return (values.size() & 1) == 1 ? values.get(middle) : (values.get(middle - 1) + values.get(middle)) / 2;
    }

    private record PairKey(Set<String> positive, Set<String> negative) {
    }

    /** 其余正负词条相同时，候选的中位价格比及优势组数。 */
    record PriceComparison(double ratio, int wins, int groups) {
    }
}
