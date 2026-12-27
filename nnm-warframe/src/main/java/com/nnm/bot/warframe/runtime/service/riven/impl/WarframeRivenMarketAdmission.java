package com.nnm.bot.warframe.runtime.service.riven.impl;

import com.nnm.bot.warframe.runtime.pojo.dto.riven.WarframeRivenMarketListingDTO;
import com.nnm.bot.warframe.runtime.service.riven.impl.WarframeRivenLensGuidance.Evidence;
import com.nnm.bot.warframe.runtime.service.riven.impl.WarframeRivenMarketPriceGroups.PriceComparison;
import com.nnm.bot.warframe.runtime.service.riven.impl.WarframeRivenMarketRanking.StatScore;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/** 在融合补入之后复核正面榜成员，将最终名单交给常规的高价重排。 */
final class WarframeRivenMarketAdmission {
    private static final int LIMIT = WarframeRivenMarketRanking.DISPLAY_LIMIT;
    private static final int MIN_LAYOUT_LISTINGS = 5;
    private static final int SITUATIONAL_TIER = 1;
    private static final int MIN_SUPPORTED_TIER = 2;
    private static final int FIRST_TAIL_INDEX = 3;
    private static final Comparator<PriceChallenge> CHALLENGE_ORDER =
        Comparator.comparingDouble((PriceChallenge challenge) -> challenge.comparison().ratio())
            .thenComparingInt(challenge -> challenge.comparison().wins())
            .thenComparingInt(challenge -> challenge.comparison().groups())
            .thenComparing(challenge -> challenge.candidate().code(), Comparator.reverseOrder())
            .thenComparing(challenge -> challenge.incumbent().code(), Comparator.reverseOrder());

    /** 此类型通过静态成员使用，无需创建实例。 */
    private WarframeRivenMarketAdmission() {}

    /**
     * 先核对由小卡型样本推入前五的情境融合，再让有重复同配溢价的候选竞争一个榜尾席位。
     *
     * @param ranked P50 的完整基础排名
     * @param shortlist 已完成融合补入的名单
     * @param base P50 挂牌
     * @param focused P60 挂牌
     * @param combination 全量挂牌中唯一达标的常见三正组合，无排名含义
     * @param hints 44bananas 售卖候选
     * @param reference RivenLens 变体分档
     * @param saleHintMaxWeight 原有售卖候选加分上限
     * @return 待重排的前五名单
     */
    static List<StatScore> review(List<StatScore> ranked, List<StatScore> shortlist,
        List<WarframeRivenMarketListingDTO> base, List<WarframeRivenMarketListingDTO> focused, Set<String> combination,
        Set<String> hints, Evidence reference, double saleHintMaxWeight) {
        if (ranked.size() <= LIMIT)
            return shortlist;
        Set<String> marketLeaders = codes(ranked.subList(0, LIMIT));
        List<StatScore> selected = new ArrayList<>(shortlist);
        Set<String> protectedCodes = new HashSet<>();
        for (StatScore stat : shortlist) {
            if (!marketLeaders.contains(stat.code()) || reference.fusionTiers().containsKey(stat.code()))
                protectedCodes.add(stat.code());
        }
        Set<String> displaced = replaceThinSpecialists(ranked, selected, marketLeaders, base, hints, reference,
            saleHintMaxWeight, protectedCodes);
        PriceChallenge challenge =
            strongestTailChallenge(ranked, selected, base, focused, combination, displaced, protectedCodes);
        if (challenge != null)
            replace(selected, challenge.incumbent(), challenge.candidate());
        return List.copyOf(selected);
    }

    /**
     * 用证据更充分的挑战词条替换支持量不足的候选。
     *
     * @param ranked 排序后的
     * @param selected 已选
     * @param marketLeaders 市场{@code Leaders}
     * @param base 基准
     * @param hints 辅助提示
     * @param reference 引用
     * @param saleHintMaxWeight 销售{@code Hint}最大权重
     * @param protectedCodes 受保护的编码集合
     * @return 匹配到的字符串集合
     */
    private static Set<String> replaceThinSpecialists(List<StatScore> ranked, List<StatScore> selected,
        Set<String> marketLeaders, List<WarframeRivenMarketListingDTO> base, Set<String> hints, Evidence reference,
        double saleHintMaxWeight, Set<String> protectedCodes) {
        List<StatScore> situational = selected.stream()
            .filter(stat -> marketLeaders.contains(stat.code())
                && reference.fusionTiers().getOrDefault(stat.code(), 0) == SITUATIONAL_TIER
                && !hints.contains(stat.code()))
            .toList();
        if (situational.isEmpty())
            return Set.of();
        Set<String> stable = codes(
            WarframeRivenMarketRanking.positiveWithSupportedLayouts(base, hints, saleHintMaxWeight, MIN_LAYOUT_LISTINGS)
                .stream().limit(LIMIT).toList());
        Set<String> displaced = new HashSet<>();
        for (StatScore incumbent : situational) {
            if (stable.contains(incumbent.code()))
                continue;
            Set<String> occupied = codes(selected);
            // 只有去掉薄弱卡型的单独加成后仍在前五、且两份资料都支持的候选能接替。
            StatScore replacement = ranked.stream()
                .filter(stat -> stat.count() > incumbent.count() && stable.contains(stat.code())
                    && !occupied.contains(stat.code()) && !displaced.contains(stat.code())
                    && hints.contains(stat.code())
                    && reference.tiers().getOrDefault(stat.code(), 0) >= MIN_SUPPORTED_TIER)
                .findFirst().orElse(null);
            if (replacement != null) {
                replace(selected, incumbent, replacement);
                displaced.add(incumbent.code());
                protectedCodes.add(replacement.code());
            }
        }
        return displaced;
    }

    /** 常规同配溢价优先。仅在高价样本完全缺少同配对照时，允许常见组合的榜外成员用选词样本复核。 */
    private static PriceChallenge strongestTailChallenge(List<StatScore> ranked, List<StatScore> selected,
        List<WarframeRivenMarketListingDTO> base, List<WarframeRivenMarketListingDTO> focused, Set<String> combination,
        Set<String> displaced, Set<String> protectedCodes) {
        List<StatScore> tail =
            selected.stream().skip(FIRST_TAIL_INDEX).filter(stat -> !protectedCodes.contains(stat.code())).toList();
        if (tail.isEmpty() || focused.isEmpty())
            return null;
        Set<String> occupied = codes(selected);
        List<Map<String, Double>> groups =
            WarframeRivenMarketPriceGroups.forPositiveListings(focused).representativePrices();
        List<StatScore> reserves = ranked.stream()
            .filter(stat -> !occupied.contains(stat.code()) && !displaced.contains(stat.code())).toList();
        PriceChallenge regular = strongestPremium(reserves, tail, groups);
        if (regular != null || base.size() == focused.size() || occupied.containsAll(combination))
            return regular;

        // 只复核缺席的一项，不能挤掉同组合成员，也不能用较低价样本推翻已有的高价对照。
        Set<String> missing = new HashSet<>(combination);
        missing.removeAll(occupied);
        if (missing.size() != 1)
            return null;
        StatScore candidate = reserves.stream().filter(stat -> missing.contains(stat.code())).findFirst().orElse(null);
        if (candidate == null)
            return null;
        List<StatScore> comparableTail =
            tail.stream().filter(stat -> !combination.contains(stat.code()) && candidate.count() >= stat.count())
                .filter(stat -> groups.stream()
                    .noneMatch(group -> group.containsKey(candidate.code()) && group.containsKey(stat.code())))
                .toList();
        if (comparableTail.isEmpty())
            return null;
        return strongestPremium(List.of(candidate), comparableTail,
            WarframeRivenMarketPriceGroups.forPositiveListings(base).representativePrices());
    }

    /** 两个价格分位沿用同一分差限制、同配组数和溢价门槛，最多替换一个榜尾席位。 */
    private static PriceChallenge strongestPremium(List<StatScore> reserves, List<StatScore> tail,
        List<Map<String, Double>> groups) {
        PriceChallenge best = null;
        for (StatScore candidate : reserves) {
            for (StatScore incumbent : tail) {
                if (incumbent.score() - candidate.score() > WarframeRivenMarketRanking.MAX_TAIL_SCORE_GAP)
                    continue;
                PriceComparison comparison = WarframeRivenMarketPriceGroups
                    .confirmedAdvantage(candidate.code(), incumbent.code(), groups).orElse(null);
                if (comparison == null)
                    continue;
                PriceChallenge challenge = new PriceChallenge(candidate, incumbent, comparison);
                if (best == null || CHALLENGE_ORDER.compare(challenge, best) > 0)
                    best = challenge;
            }
        }
        return best;
    }

    /**
     * 提取参与热门词条评估的词条编码。
     *
     * @param scores {@code scores}
     * @return 匹配到的字符串集合
     */
    private static Set<String> codes(List<StatScore> scores) {
        return scores.stream().map(StatScore::code).collect(Collectors.toUnmodifiableSet());
    }

    /**
     * 移除{@code replace}。
     *
     * @param selected 已选
     * @param incumbent {@code incumbent}
     * @param candidate 候选
     */
    private static void replace(List<StatScore> selected, StatScore incumbent, StatScore candidate) {
        selected.remove(incumbent);
        selected.add(candidate);
    }

    /** 由重复同配价差支持的正面榜尾替换。 */
    private record PriceChallenge(StatScore candidate, StatScore incumbent, PriceComparison comparison) {
    }
}
