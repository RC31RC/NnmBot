package com.nnm.bot.warframe.runtime.service.riven.impl;

import com.nnm.bot.warframe.runtime.constant.WarframeRivenStatType;
import com.nnm.bot.warframe.persistent.curated.constant.WarframeRivenSpliceFamily;
import com.nnm.bot.warframe.persistent.curated.pojo.dto.reference.WarframeCommunityRecordDTO.RivenSpliceDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.riven.WarframeRivenMarketListingDTO;
import com.nnm.bot.warframe.runtime.service.riven.impl.WarframeRivenLensGuidance.Evidence;
import com.nnm.bot.warframe.runtime.service.riven.impl.WarframeRivenMarketRanking.StatScore;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/** 用成品挂牌和可实际融合的挂牌交叉验证榜尾候选。 */
final class WarframeRivenMarketFusionEvidence {
    private static final int MIN_RESULT_LISTINGS = 3;
    private static final int MIN_READY_LISTINGS = 2;
    private static final int MIN_MATCHED_OFFERS = 2;
    private static final int MIN_MATCHED_ALTERNATIVES = 2;
    /** 榜尾补入从第 4 名开始，前三项可与融合词条并存。 */
    private static final int FIRST_TAIL_INDEX = 3;
    /** 候选仍须有至少一半入榜线的市场支持。 */
    private static final double MIN_CUTOFF_RATIO = .5;
    /** 额外补入的成品至少应有被替换项一半的选词区挂牌，避免少数报价压过广泛支持。 */
    private static final double MIN_LISTING_RATIO = .5;
    /** 第二次补入仍需接近被替换项的市场支持，避免两组稀有高价样本一起挤掉常见词条。 */
    private static final double MIN_SECOND_SUPPORT_RATIO = .5;
    private static final int STRONG_FUSION_TIER = 2;
    private static final int PREFERRED_TIER = 3;
    /** 由多种高价搭配确认强力融合在市场上有持续支持。 */
    private static final int MIN_STRONG_FUSION_COMBINATIONS = 6;

    /** 此类型通过静态成员使用，无需创建实例。 */
    private WarframeRivenMarketFusionEvidence() {}

    /**
     * 返回符合当前条件的{@code shortlist}集合。
     *
     * @param type 类型
     * @param ranked 排序后的
     * @param saleHints 销售辅助提示
     * @param recipes {@code recipes}
     * @param listings 挂单
     * @param fusionTiers 融合{@code Tiers}
     * @param minimumPremiumRatio 下限{@code PremiumRatio}
     * @return 匹配到的属性分数列表
     */
    static List<StatScore> shortlist(WarframeRivenStatType type, List<StatScore> ranked, Set<String> saleHints,
        List<RivenSpliceDTO> recipes, List<WarframeRivenMarketListingDTO> listings, Map<String, Integer> fusionTiers,
        double minimumPremiumRatio) {
        int limit = WarframeRivenMarketRanking.DISPLAY_LIMIT;
        if (ranked.size() <= limit)
            return ranked;
        List<StatScore> leading = ranked.subList(0, limit);
        WarframeRivenSpliceFamily family = WarframeRivenCardRules.spliceFamily(type);
        if (family == null)
            return leading;
        double cutoff = leading.getLast().score();
        // 售卖候选用成品与原料组合相互核对。RivenLens 的各档融合建议也可由重复成品价差佐证。
        List<RivenSpliceDTO> applicable = applicableRecipes(family, recipes);
        List<StatScore> reserves = ranked.subList(limit, ranked.size());
        boolean hasFusionReserve = reserves.stream()
            .anyMatch(row -> row.count() >= MIN_RESULT_LISTINGS && fusionTiers.containsKey(row.code()));
        WarframeRivenMarketPriceGroups priceGroups = hasFusionReserve && !listings.isEmpty()
            ? WarframeRivenMarketPriceGroups.forPositiveListings(listings) : null;
        List<Admission> admissions = new ArrayList<>();
        for (StatScore candidate : reserves) {
            if (candidate.count() < MIN_RESULT_LISTINGS)
                continue;
            List<RivenSpliceDTO> recipesForCandidate =
                applicable.stream().filter(recipe -> recipe.resultAttribute().equals(candidate.code())).toList();
            if (recipesForCandidate.isEmpty())
                continue;
            if (candidate.score() >= MIN_CUTOFF_RATIO * cutoff && saleHints.contains(candidate.code())) {
                List<RivenSpliceDTO> supported =
                    recipesForCandidate.stream().filter(recipe -> listings.stream().filter(row -> ready(row, recipe))
                        .limit(MIN_READY_LISTINGS).count() == MIN_READY_LISTINGS).toList();
                if (!supported.isEmpty()) {
                    admissions.add(new Admission(candidate, supported, true, 0));
                    continue;
                }
            }
            if (priceGroups != null && fusionTiers.containsKey(candidate.code())) {
                double premium =
                    priceGroups.corroboratedPremium(candidate.code(), MIN_MATCHED_OFFERS, MIN_MATCHED_ALTERNATIVES)
                        .orElse(Double.NEGATIVE_INFINITY);
                if (premium >= minimumPremiumRatio)
                    admissions.add(new Admission(candidate, recipesForCandidate, false, premium));
            }
        }
        admissions.sort(Comparator.comparing(Admission::saleBacked).reversed()
            .thenComparing(Comparator.comparingDouble(Admission::premium).reversed()));
        return fillTail(leading, applicable, cutoff, admissions);
    }

    /**
     * 当常规复核没有换位证据时，让有足够独立挂牌搭配的强力融合竞争普通榜尾词条。
     *
     * @param type 已确认的武器类别
     * @param ranked P50 评分及挂牌数
     * @param leading 已经完成常规复核的前五
     * @param recipes 受管融合配方
     * @param focused P60 挂牌
     * @param saleHints 44bananas 候选
     * @param reference RivenLens 变体分档
     * @return 至多补入一个强力融合的前五名单
     */
    static List<StatScore> admitSupportedStrongFusion(WarframeRivenStatType type, List<StatScore> ranked,
        List<StatScore> leading, List<RivenSpliceDTO> recipes, List<WarframeRivenMarketListingDTO> focused,
        Set<String> saleHints, Evidence reference) {
        WarframeRivenSpliceFamily family = WarframeRivenCardRules.spliceFamily(type);
        if (family == null || focused.isEmpty() || leading.size() <= FIRST_TAIL_INDEX)
            return leading;
        Set<String> selected = leading.stream().map(StatScore::code).collect(Collectors.toUnmodifiableSet());
        Map<String, List<RivenSpliceDTO>> byResult =
            applicableRecipes(family, recipes).stream().collect(Collectors.groupingBy(RivenSpliceDTO::resultAttribute));
        List<StatScore> candidates = ranked.stream()
            .filter(stat -> !selected.contains(stat.code()) && stat.count() >= MIN_STRONG_FUSION_COMBINATIONS
                && byResult.containsKey(stat.code()) && (!reference.fusionTiers().containsKey(stat.code())
                    || reference.fusionTiers().get(stat.code()) >= STRONG_FUSION_TIER))
            .toList();
        if (candidates.isEmpty())
            return leading;
        WarframeRivenMarketPriceGroups prices = WarframeRivenMarketPriceGroups.forPositiveListings(focused);
        List<StrongFusion> supported = candidates.stream()
            .map(stat -> new StrongFusion(stat, prices.quotedCombinations(stat.code()),
                reference.fusionTiers().getOrDefault(stat.code(), 0)))
            .filter(candidate -> candidate.combinations() >= MIN_STRONG_FUSION_COMBINATIONS)
            .sorted(
                Comparator.comparingInt(StrongFusion::tier).thenComparingInt(StrongFusion::combinations).reversed()
                    .thenComparing(Comparator
                        .comparingDouble((StrongFusion strongFusion) -> strongFusion.stat().score()).reversed()))
            .toList();
        List<Map<String, Double>> matches = prices.representativePrices(Set.of());
        for (int index = leading.size() - 1; index >= FIRST_TAIL_INDEX; index--) {
            StatScore incumbent = leading.get(index);
            String code = incumbent.code();
            if (saleHints.contains(code) || byResult.containsKey(code) || reference.fusionTiers().containsKey(code)
                || reference.tiers().getOrDefault(code, 0) >= PREFERRED_TIER)
                continue;
            int currentCombinations = prices.quotedCombinations(code);
            for (StrongFusion candidate : supported) {
                String fusion = candidate.stat().code();
                // 缺少分档时只竞争末席，先确认高价区仍有足够供给。明确的情境档不走这条路径。
                if (candidate.tier() == 0 && (index != WarframeRivenMarketRanking.DISPLAY_LIMIT - 1
                    || !marketSupportsFusion(candidate.stat(), incumbent, focused)))
                    continue;
                // 至少达到在榜词条的三分之二的独立搭配数，且在榜词条没有可重复的同配溢价。
                if (candidate.stat().count() < incumbent.count() * MIN_LISTING_RATIO
                    || candidate.combinations() * 3 < currentCombinations * 2
                    || byResult.get(fusion).stream().anyMatch(
                        recipe -> code.equals(recipe.firstAttribute()) || code.equals(recipe.secondAttribute()))
                    || WarframeRivenMarketPriceGroups.confirmedAdvantage(code, fusion, matches).isPresent())
                    continue;
                List<StatScore> result = new ArrayList<>(leading);
                result.remove(index);
                result.add(candidate.stat());
                return List.copyOf(result);
            }
        }
        return leading;
    }

    /** 缺失分档时，要求两层覆盖都接近在榜词条，且独立搭配达标的成品报价中位数不低于对手。 */
    private static boolean marketSupportsFusion(StatScore candidate, StatScore incumbent,
        List<WarframeRivenMarketListingDTO> focused) {
        if (incumbent.score() - candidate.score() > WarframeRivenMarketRanking.MAX_TAIL_SCORE_GAP
            || candidate.count() < incumbent.count() * WarframeRivenMarketRanking.MIN_COMPARABLE_COVERAGE)
            return false;
        List<Double> offers = WarframeRivenMarketPriceGroups.positivePrices(focused, candidate.code());
        List<Double> comparison = WarframeRivenMarketPriceGroups.positivePrices(focused, incumbent.code());
        return comparison.size() >= MIN_RESULT_LISTINGS
            && offers.size() >= comparison.size() * WarframeRivenMarketRanking.MIN_COMPARABLE_COVERAGE
            && WarframeRivenMarketPriceGroups.medianSorted(offers) >= WarframeRivenMarketPriceGroups
                .medianSorted(comparison);
    }

    /**
     * 返回符合当前条件的{@code applicableRecipes}集合。
     *
     * @param family 武器族
     * @param recipes {@code recipes}
     * @return 匹配到的紫卡词条融合DTO列表
     */
    private static List<RivenSpliceDTO> applicableRecipes(WarframeRivenSpliceFamily family,
        List<RivenSpliceDTO> recipes) {
        return recipes.stream().filter(recipe -> family.getCode().equals(recipe.weaponFamily())
            || WarframeRivenSpliceFamily.ANY.getCode().equals(recipe.weaponFamily())).toList();
    }

    /**
     * 检查{@code ready}是否满足条件。
     *
     * @param listing 挂单
     * @param recipe {@code recipe}
     * @return 检查通过时返回 true
     */
    private static boolean ready(WarframeRivenMarketListingDTO listing, RivenSpliceDTO recipe) {
        Set<String> positive = listing.positive();
        return positive.contains(recipe.firstAttribute()) && positive.contains(recipe.secondAttribute())
            && !positive.contains(recipe.resultAttribute());
    }

    /**
     * 补齐{@code Tail}。
     *
     * @param leading 前缀
     * @param applicable {@code applicable}
     * @param cutoff 截止点
     * @param admissions {@code admissions}
     * @return 匹配到的属性分数列表
     */
    private static List<StatScore> fillTail(List<StatScore> leading, List<RivenSpliceDTO> applicable, double cutoff,
        List<Admission> admissions) {
        List<StatScore> result = new ArrayList<>(leading);
        Set<String> protectedCodes = new HashSet<>();
        applicable.forEach(recipe -> protectedCodes.add(recipe.resultAttribute()));
        boolean alreadyAdmitted = false;
        for (Admission admission : admissions) {
            for (int index = result.size() - 1; index >= FIRST_TAIL_INDEX; index--) {
                StatScore current = result.get(index);
                if (admission.candidate().count() < current.count() * MIN_LISTING_RATIO
                    || current.score() - cutoff > WarframeRivenMarketRanking.MAX_TAIL_SCORE_GAP
                    || protectedCodes.contains(current.code())
                    || (alreadyAdmitted && admission.candidate().score() < MIN_SECOND_SUPPORT_RATIO * current.score())
                    || admission.recipes().stream().anyMatch(recipe -> current.code().equals(recipe.firstAttribute())
                        || current.code().equals(recipe.secondAttribute())))
                    continue;
                // 补入只确定前五成员。保留其余成员的初始相对次序，随后以更高价样本统一重排。
                result.remove(index);
                result.add(admission.candidate());
                alreadyAdmitted = true;
                // 已补入的成品与其仍在榜上的可用原料不会再被下一位候选替换。
                protectedCodes.add(admission.candidate().code());
                admission.recipes().forEach(recipe -> {
                    protectedCodes.add(recipe.firstAttribute());
                    protectedCodes.add(recipe.secondAttribute());
                });
                break;
            }
        }
        return List.copyOf(result);
    }

    /** 售卖与挂牌证据仅用于挑选榜尾可入榜的候选。 */
    private record Admission(StatScore candidate, List<RivenSpliceDTO> recipes, boolean saleBacked, double premium) {
    }

    /** 已确认搭配广度的融合候选，tier 为 0 表示参考源未分档。 */
    private record StrongFusion(StatScore stat, int combinations, int tier) {
    }
}
