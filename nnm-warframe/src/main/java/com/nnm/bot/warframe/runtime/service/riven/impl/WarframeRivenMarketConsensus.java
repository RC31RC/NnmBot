package com.nnm.bot.warframe.runtime.service.riven.impl;

import com.nnm.bot.warframe.runtime.pojo.dto.riven.WarframeRivenMarketListingDTO;
import com.nnm.bot.warframe.runtime.service.riven.impl.WarframeRivenMarketRanking.StatScore;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import static com.nnm.bot.warframe.runtime.constant.WarframeRivenAnalysisConstants.MAX_POSITIVE_STATS;
import static com.nnm.bot.warframe.runtime.service.riven.impl.WarframeRivenMarketSampler.MIN_LISTINGS;

/** 同一轮已去重挂牌的正面覆盖。仅辅助难分高下的候选，不将组合次数再计入历史支持率。 */
record WarframeRivenMarketConsensus(Map<String, Integer> coverage, Map<String, Integer> recurring, Set<String> leading,
    Set<String> disputed) {

    /** 每张卡在每个词条上只贡献一次。所有达标三正组合均参与，只有唯一最高频组合可供原有宽价格区间复核。 */
    static WarframeRivenMarketConsensus observe(List<WarframeRivenMarketListingDTO> listings, Set<String> disputed) {
        Map<String, Integer> coverage = new HashMap<>();
        listings.forEach(row -> row.positive().forEach(code -> coverage.merge(code, 1, Integer::sum)));
        Map<Set<String>,
            List<WarframeRivenMarketListingDTO>> groups = listings.stream()
                .filter(row -> row.positive().size() == MAX_POSITIVE_STATS && row.negative().size() == 1)
                .collect(Collectors.groupingBy(WarframeRivenMarketListingDTO::positive));

        Map<String, Integer> recurring = new HashMap<>();
        Set<String> leading = Set.of();
        int highest = 0;
        for (Map.Entry<Set<String>, List<WarframeRivenMarketListingDTO>> group : groups.entrySet()) {
            List<WarframeRivenMarketListingDTO> offers = group.getValue();
            // 与争议正面绑定的组合只能计入总体出现次数，不能再作为独立证据帮助其他词条换位。
            boolean diverse = offers.size() >= MIN_LISTINGS && Collections.disjoint(group.getKey(), disputed)
                && offers.stream().map(WarframeRivenMarketListingDTO::negative).distinct().limit(2).count() == 2;
            if (diverse)
                group.getKey().forEach(code -> recurring.merge(code, offers.size(), Integer::sum));
            if (offers.size() >= highest) {
                leading = diverse && offers.size() > highest ? group.getKey() : Set.of();
                highest = offers.size();
            }
        }
        return new WarframeRivenMarketConsensus(Map.copyOf(coverage), Map.copyOf(recurring), Set.copyOf(leading),
            Set.copyOf(disputed));
    }

    /** 只有高价样本充足、全量和主流组合覆盖同时领先时才辅助换位。正负分歧不能靠原始频次抵消。 */
    boolean favors(StatScore candidate, StatScore incumbent) {
        return coverageLead(candidate, incumbent) > 0;
    }

    /** 两项覆盖的相对优势取几何平均。任何一项没有领先均不能换位，微弱领先只能补偿较小分差。 */
    double coverageLead(StatScore candidate, StatScore incumbent) {
        if (Math.min(candidate.count(), incumbent.count()) < MIN_LISTINGS || disputed.contains(candidate.code()))
            return 0;
        return Math.sqrt(relativeLead(coverage, candidate.code(), incumbent.code())
            * relativeLead(recurring, candidate.code(), incumbent.code()));
    }

    /** 相对于挑战者的覆盖量计算净领先比例，范围为零至一。 */
    private static double relativeLead(Map<String, Integer> counts, String candidate, String incumbent) {
        int count = counts.getOrDefault(candidate, 0);
        int lead = count - counts.getOrDefault(incumbent, 0);
        return lead > 0 ? (double)lead / count : 0;
    }

    /** 多个在榜项均可被替换时，优先让出主流组合和全量覆盖较少的席位。 */
    Comparator<StatScore> weakestFirst() {
        return Comparator.comparingInt((StatScore stat) -> recurring.getOrDefault(stat.code(), 0))
            .thenComparingInt(stat -> coverage.getOrDefault(stat.code(), 0)).thenComparingDouble(StatScore::score);
    }
}
