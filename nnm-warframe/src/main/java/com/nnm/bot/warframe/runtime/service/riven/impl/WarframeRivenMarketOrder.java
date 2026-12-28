package com.nnm.bot.warframe.runtime.service.riven.impl;

import com.nnm.bot.warframe.runtime.pojo.dto.riven.WarframeRivenMarketListingDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.riven.WarframeRivenMarketSampleDTO;
import com.nnm.bot.warframe.runtime.service.riven.impl.WarframeRivenLensGuidance.Evidence;
import com.nnm.bot.warframe.runtime.service.riven.impl.WarframeRivenMarketRanking.StatScore;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/** 用同卡型报价和挂牌支持度重排已入选的正词条。 */
final class WarframeRivenMarketOrder {
    private static final Duration RECENT_HALF_LIFE = Duration.ofDays(14);
    private static final int MIN_RECENT_LISTINGS = 3;
    private static final int MIN_PRICE_GROUPS = 3;
    private static final int MIN_LEADING_PRICE_GROUPS = 6;
    private static final double MIN_LOG_PREMIUM = Math.log(1.08);
    /** 样本数和报价分歧折算后，剩下的价差仍需足以支持一次换位。 */
    private static final double MIN_WEIGHTED_PREMIUM = MIN_LOG_PREMIUM / 2;
    private static final int PRIOR_LISTINGS = 6;
    /** 把同卡型的挂牌支持率差折入对数价差，并保留价差的主导权。 */
    private static final double SUPPORT_WEIGHT = .35;
    private static final double RECENT_LEAD = .03;
    private static final double MIN_RECENT_GAIN = .02;
    private static final double MAX_NARROWED_GAP = .04;
    private static final double NEAR_TIE_SCORE_MARGIN = .08;
    private static final double MIN_REFERENCE_LEAD = .01;
    /** 已选热门的前两项继续由可比较报价定序。 */
    private static final int FIRST_REVIEWED_TAIL = 2;
    private static final int MIN_FUSION_VARIANTS = 2;
    private static final int MIN_RECENT_FUSION_OFFERS = 2;

    /** 此类型通过静态成员使用，无需创建实例。 */
    private WarframeRivenMarketOrder() {}

    /**
     * 根据市场和参考证据调整词条榜的顺序。
     *
     * @param shortlist {@code shortlist}
     * @param base 基准
     * @param now 执行本操作使用的当前时刻
     * @param reference 引用
     * @param lensMaxWeight RivenLens最大权重
     * @param consensus 同一批挂牌的全量与主流组合覆盖
     * @return 匹配到的属性分数列表
     */
    static List<StatScore> reorder(List<StatScore> shortlist, List<WarframeRivenMarketListingDTO> base, Instant now,
        Evidence reference, double lensMaxWeight, WarframeRivenMarketConsensus consensus) {
        if (shortlist.size() < 2 || base.isEmpty())
            return shortlist;
        Set<String> selected = shortlist.stream().map(StatScore::code).collect(Collectors.toUnmodifiableSet());
        List<Double> prices = base.stream().map(row -> (double)row.price()).sorted().toList();
        double cap = WarframeRivenMarketPriceGroups.priceCap(prices);
        double middle = WarframeRivenMarketPriceGroups.medianSorted(prices);
        Map<Integer, Layout> layouts = new HashMap<>();
        for (WarframeRivenMarketListingDTO warframeRivenMarketListing : base) {
            int size = warframeRivenMarketListing.positive().size();
            long age = Math.max(0, Duration.between(warframeRivenMarketListing.createdAt(), now).toSeconds());
            double weight = Math.sqrt(Math.min(warframeRivenMarketListing.price(), cap) / middle);
            layouts.computeIfAbsent(size, ignored -> new Layout(cap)).add(warframeRivenMarketListing, selected, weight,
                age);
        }
        List<Layout> samples = List.copyOf(layouts.values());
        samples.forEach(layout -> layout.prepareComparisons(consensus.disputed()));

        List<StatScore> ordered = new ArrayList<>(shortlist);
        // 逐项向前插入。必须逐一胜过相邻项，每对候选只比较一次，避免跨位互换反复使用同一组报价。
        for (int start = 1; start < ordered.size(); start++) {
            for (int challenger = start; challenger > 0; challenger--) {
                int index = challenger - 1;
                StatScore incumbent = ordered.get(index);
                StatScore candidate = ordered.get(challenger);
                String leadingCode = incumbent.code();
                String challengerCode = candidate.code();
                List<LayoutVote> votes =
                    samples.stream().map(layout -> layout.compare(leadingCode, challengerCode)).toList();
                // 小样本溢价不能同时推翻选词阶段的明显分差和挂牌覆盖优势。两种卡型独立计组。
                if (incumbent.score() - candidate.score() > WarframeRivenMarketRanking.MAX_TAIL_SCORE_GAP
                    && candidate.count() < incumbent.count() * WarframeRivenMarketRanking.MIN_COMPARABLE_COVERAGE
                    && votes.stream().mapToInt(LayoutVote::comparisonGroups).sum() < MIN_LEADING_PRICE_GROUPS)
                    break;
                int price = pricePreference(votes, index == 0);
                if (price < 0 || price == 0 && (index == 0
                    || !nearTiePreference(incumbent, candidate, votes, reference, lensMaxWeight, consensus)))
                    break;
                Collections.swap(ordered, index, challenger);
            }
        }
        return List.copyOf(ordered);
    }

    /**
     * 同配报价不足时，只复核榜尾的相邻项。普通词条需要相近覆盖且近期供给和价位同时占优，融合词条需要独立搭配和近期成品报价。
     *
     * @param ordered 已由同配、时效和分档计算的上榜词条
     * @param sample 本轮选词及高价复核样本
     * @param now 用于判断近期挂牌的参考时刻
     * @param reference 当前武器的融合分档
     * @param fusionPremium 融合成品最低溢价比例
     * @param consensus 防止仅靠近期挂牌推翻已有的双重覆盖优势
     * @return 复核后的榜单，首两项和上榜集合保持原样
     */
    static List<StatScore> reviewTail(List<StatScore> ordered, WarframeRivenMarketSampleDTO sample, Instant now,
        Evidence reference, double fusionPremium, WarframeRivenMarketConsensus consensus) {
        if (ordered.size() <= FIRST_REVIEWED_TAIL + 1 || sample.reorderListings().isEmpty())
            return ordered;
        List<WarframeRivenMarketListingDTO> focused = sample.reorderListings();
        WarframeRivenMarketPriceGroups comparisons = WarframeRivenMarketPriceGroups.forPositiveListings(focused);
        // 已有充分对照时，不能因去掉争议组合而改走证据更弱的近期报价换位。
        List<Map<String, Double>> comparablePrices = comparisons.representativePrices(Set.of());
        Instant recentSince = now.minus(RECENT_HALF_LIFE);
        List<StatScore> reviewed = new ArrayList<>(ordered);
        for (int index = FIRST_REVIEWED_TAIL; index < reviewed.size() - 1; index++) {
            String current = reviewed.get(index).code();
            String next = reviewed.get(index + 1).code();
            if (comparablePrices.stream().filter(group -> group.containsKey(current) && group.containsKey(next))
                .limit(MIN_PRICE_GROUPS).count() == MIN_PRICE_GROUPS)
                continue;
            if (reference.fusionTiers().containsKey(current))
                continue;
            boolean promote = reference.fusionTiers().containsKey(next)
                ? index == reviewed.size() - 2 && comparisons.quotedCombinations(next) >= MIN_FUSION_VARIANTS
                    && recentFusionPremium(focused, current, next, recentSince, fusionPremium)
                : recentOrdinaryLead(sample.listings(), current, next, recentSince);
            if (promote && !consensus.favors(reviewed.get(index), reviewed.get(index + 1)))
                Collections.swap(reviewed, index, index + 1);
        }
        return List.copyOf(reviewed);
    }

    /** @return 覆盖相近且近期挂牌数、总体挂牌中位价均占优时为真。 */
    private static boolean recentOrdinaryLead(List<WarframeRivenMarketListingDTO> listings, String current, String next,
        Instant recentSince) {
        List<WarframeRivenMarketListingDTO> incumbent = offers(listings, current);
        List<WarframeRivenMarketListingDTO> challenger = offers(listings, next);
        if (incumbent.size() < WarframeRivenMarketSampler.MIN_LISTINGS
            || challenger.size() < WarframeRivenMarketSampler.MIN_LISTINGS
            || challenger.size() < incumbent.size() * WarframeRivenMarketRanking.MIN_COMPARABLE_COVERAGE)
            return false;
        long recentChallenger = challenger.stream().filter(row -> !row.createdAt().isBefore(recentSince)).count();
        long recentIncumbent = incumbent.stream().filter(row -> !row.createdAt().isBefore(recentSince)).count();
        return recentChallenger >= MIN_RECENT_LISTINGS && recentChallenger > recentIncumbent
            && WarframeRivenMarketPriceGroups.premium(medianOffer(challenger),
                medianOffer(incumbent)) >= MIN_LOG_PREMIUM;
    }

    /** @return 两份以上近期融合成品均达到常规候选报价，且中位数达到配置的溢价率时为真。 */
    private static boolean recentFusionPremium(List<WarframeRivenMarketListingDTO> listings, String current,
        String fusion, Instant recentSince, double premium) {
        List<WarframeRivenMarketListingDTO> incumbent = offers(listings, current);
        if (incumbent.size() < WarframeRivenMarketSampler.MIN_LISTINGS)
            return false;
        double referencePrice = medianOffer(incumbent);
        List<WarframeRivenMarketListingDTO> comparable = offers(listings, fusion).stream()
            .filter(row -> !row.createdAt().isBefore(recentSince) && row.price() >= referencePrice).toList();
        if (comparable.size() < MIN_RECENT_FUSION_OFFERS)
            return false;
        double cap = WarframeRivenMarketPriceGroups
            .priceCap(listings.stream().map(row -> (double)row.price()).sorted().toList());
        double recentMedian = WarframeRivenMarketPriceGroups
            .medianSorted(comparable.stream().map(row -> Math.min(row.price(), cap)).sorted().toList());
        return recentMedian >= referencePrice * (1 + premium);
    }

    /** @return 含该正词条的挂牌。 */
    private static List<WarframeRivenMarketListingDTO> offers(List<WarframeRivenMarketListingDTO> listings,
        String code) {
        return listings.stream().filter(row -> row.positive().contains(code)).toList();
    }

    /** @return 非空挂牌样本的报价中位数，避免单笔极端报价决定普通词条排名。 */
    private static double medianOffer(List<WarframeRivenMarketListingDTO> offers) {
        return WarframeRivenMarketPriceGroups
            .medianSorted(offers.stream().map(row -> (double)row.price()).sorted().toList());
    }

    /**
     * 计算或读取价格偏好。
     *
     * @param votes {@code votes}
     * @param firstPlace 第一项{@code Place}
     * @return 价格偏好
     */
    private static int pricePreference(List<LayoutVote> votes, boolean firstPlace) {
        double score = votes.stream().mapToDouble(LayoutVote::priceVote).sum();
        if (Math.abs(score) < MIN_WEIGHTED_PREMIUM)
            return 0;
        int direction = (int)Math.signum(score);
        if (!firstPlace || direction <= 0)
            return direction;
        // 榜首需要多组报价，或一个卡型内有多组同向价差且挂牌支持度也占优。
        List<LayoutVote> agreeing = votes.stream().filter(vote -> vote.priceVote() > 0).toList();
        boolean enoughGroups = agreeing.stream().mapToInt(LayoutVote::agreeingGroups).sum() >= MIN_LEADING_PRICE_GROUPS;
        return enoughGroups || agreeing.stream().anyMatch(LayoutVote::confirmsLead) ? direction : 0;
    }

    /**
     * 近似同分时依次核对主流组合与全量覆盖、近期报价、参考分档。
     *
     * @param incumbent {@code incumbent}
     * @param candidate 候选
     * @param votes {@code votes}
     * @param reference 引用
     * @param lensMaxWeight RivenLens最大权重
     * @param consensus 价格筛选前的组合和覆盖证据
     * @return 检查通过时返回 true
     */
    private static boolean nearTiePreference(StatScore incumbent, StatScore candidate, List<LayoutVote> votes,
        Evidence reference, double lensMaxWeight, WarframeRivenMarketConsensus consensus) {
        if (Math.abs(candidate.score() - incumbent.score()) > NEAR_TIE_SCORE_MARGIN)
            return false;
        if (consensus.favors(candidate, incumbent))
            return true;
        if (consensus.favors(incumbent, candidate))
            return false;
        double recent = votes.stream().mapToDouble(LayoutVote::recentVote).sum();
        if (Math.abs(recent) >= MIN_RECENT_GAIN)
            return recent > 0;
        int comparisons = votes.stream().mapToInt(LayoutVote::comparisonGroups).sum();
        // 只有这两个候选之间的同配报价会降低分档的权重。
        double referenceWeight = lensMaxWeight * MIN_PRICE_GROUPS / (MIN_PRICE_GROUPS + comparisons);
        return referencePreference(incumbent, candidate, reference, referenceWeight);
    }

    /**
     * 检查引用偏好是否满足条件。
     *
     * @param incumbent {@code incumbent}
     * @param candidate 候选
     * @param reference 引用
     * @param referenceWeight 引用权重
     * @return 检查通过时返回 true
     */
    private static boolean referencePreference(StatScore incumbent, StatScore candidate, Evidence reference,
        double referenceWeight) {
        Integer firstTier = reference.tiers().get(incumbent.code());
        Integer secondTier = reference.tiers().get(candidate.code());
        if (referenceWeight <= 0 || firstTier == null || secondTier == null || secondTier <= firstTier)
            return false;
        // 市场分数已包含表格提名。外部分档只在市场分数接近时补充。
        double marketGap = candidate.score() - incumbent.score();
        return marketGap + referenceWeight * (secondTier - firstTier) / 2 >= MIN_REFERENCE_LEAD;
    }

    /**
     * 检查最近偏好是否满足条件。
     *
     * @param leading 前缀
     * @param following {@code following}
     * @param supportGap 支持间隔
     * @param recentGap 最近间隔
     * @return 检查通过时返回 true
     */
    private static boolean recentPreference(Support leading, Support following, double supportGap, double recentGap) {
        return following.recentCount >= MIN_RECENT_LISTINGS && following.recentCount > leading.recentCount
            && supportGap <= RECENT_LEAD && recentGap - supportGap >= MIN_RECENT_GAIN
            && (recentGap >= RECENT_LEAD || supportGap < 0 && recentGap >= -MAX_NARROWED_GAP);
    }

    /** 同一卡型独立累积支持度，只比较除了待替换词条外完全相同的报价。 */
    private static final class Layout {
        private final WarframeRivenMarketPriceGroups prices;
        private final Map<String, Support> support = new HashMap<>();
        private List<Map<String, Double>> comparisons = List.of();
        private int listings;
        private double totalWeight;
        private double recentWeight;

        /**
         * 初始化版式持有的状态与依赖。
         *
         * @param cap 上限
         */
        private Layout(double cap) {
            this.prices = new WarframeRivenMarketPriceGroups(cap);
        }

        /**
         * 处理{@code add}相关状态。
         *
         * @param row 当前操作使用的Warframe紫卡市场挂单
         * @param selected 已选
         * @param weight 权重
         * @param age 年龄
         */
        private void add(WarframeRivenMarketListingDTO row, Set<String> selected, double weight, long age) {
            long halfLife = RECENT_HALF_LIFE.toSeconds();
            double recent = weight * Math.pow(2, -(double)age / halfLife);
            listings++;
            totalWeight += weight;
            recentWeight += recent;
            for (String code : row.positive()) {
                if (selected.contains(code)) {
                    support.computeIfAbsent(code, ignored -> new Support()).add(weight, recent, age <= halfLife);
                    prices.add(row, code);
                }
            }
        }

        /** 准备{@code Comparisons}。 */
        private void prepareComparisons(Set<String> disputed) {
            comparisons = prices.representativePrices(disputed);
        }

        /**
         * 返回{@code compare}。
         *
         * @param leadingCode 前缀编码
         * @param challengerCode {@code challenger}编码
         * @return 版式投票
         */
        private LayoutVote compare(String leadingCode, String challengerCode) {
            Support leading = support.getOrDefault(leadingCode, Support.EMPTY);
            Support following = support.getOrDefault(challengerCode, Support.EMPTY);
            double confidence = (double)listings / (listings + PRIOR_LISTINGS);
            double supportGap = (following.weight - leading.weight) / totalWeight;
            double recentGap = (following.recentWeight - leading.recentWeight) / recentWeight;
            double recentVote = recentVote(leading, following, supportGap, recentGap) * confidence;

            List<Double> premiums = comparisons.stream()
                .filter(group -> group.containsKey(leadingCode) && group.containsKey(challengerCode))
                .map(group -> WarframeRivenMarketPriceGroups.premium(group.get(challengerCode), group.get(leadingCode)))
                .sorted().toList();
            int groups = premiums.size();
            if (groups < MIN_PRICE_GROUPS)
                return new LayoutVote(0, groups, 0, false, recentVote);
            double median = WarframeRivenMarketPriceGroups.medianSorted(premiums);
            int agreeing = (int)premiums.stream().filter(premium -> premium * median > 0).count();
            if (Math.abs(median) < MIN_LOG_PREMIUM || agreeing * 3 < groups * 2)
                return new LayoutVote(0, groups, 0, false, recentVote);

            // 有分歧时只计算净同向组数。另一个卡型缺少对照组时不产生反向价差信号。
            double priceConfidence = (double)(2 * agreeing - groups) / (groups + MIN_PRICE_GROUPS);
            double signedSupport = Math.signum(median) * supportGap * confidence;
            double priceSignal = Math.max(0, Math.abs(median) + SUPPORT_WEIGHT * signedSupport);
            double priceVote = Math.copySign(priceSignal * confidence * priceConfidence, median);
            boolean confirmsLead =
                listings >= PRIOR_LISTINGS && agreeing >= MIN_PRICE_GROUPS && supportGap > 0 && median > 0;
            return new LayoutVote(priceVote, groups, agreeing, confirmsLead, recentVote);
        }

        /**
         * 计算或读取最近投票。
         *
         * @param leading 前缀
         * @param following {@code following}
         * @param supportGap 支持间隔
         * @param recentGap 最近间隔
         * @return 最近投票
         */
        private static double recentVote(Support leading, Support following, double supportGap, double recentGap) {
            if (recentPreference(leading, following, supportGap, recentGap))
                return recentGap - supportGap;
            if (recentPreference(following, leading, -supportGap, -recentGap))
                return supportGap - recentGap;
            return 0;
        }
    }

    /** 对照价差和近期挂牌在单个卡型内换算为带置信度的方向。 */
    private record LayoutVote(double priceVote, int comparisonGroups, int agreeingGroups, boolean confirmsLead,
        double recentVote) {
    }

    private static final class Support {
        private static final Support EMPTY = new Support();
        private double weight;
        private double recentWeight;
        private int recentCount;

        /**
         * 处理{@code add}相关状态。
         *
         * @param full 完整
         * @param recent 最近
         * @param withinHalfLife {@code withinHalfLife}
         */
        private void add(double full, double recent, boolean withinHalfLife) {
            weight += full;
            recentWeight += recent;
            if (withinHalfLife)
                recentCount++;
        }
    }
}
