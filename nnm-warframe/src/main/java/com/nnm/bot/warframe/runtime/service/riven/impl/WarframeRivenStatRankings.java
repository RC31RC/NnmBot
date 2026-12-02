package com.nnm.bot.warframe.runtime.service.riven.impl;

import com.nnm.bot.warframe.runtime.pojo.vo.riven.WarframeRivenInsightsVO.DpsBuildVO;
import com.nnm.bot.warframe.runtime.pojo.vo.riven.WarframeRivenInsightsVO.DpsStatVO;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

/** 按配装榜的名次权重计算各词条的支持度。 */
final class WarframeRivenStatRankings {
    static final int DISPLAY_LIMIT = 5;

    private WarframeRivenStatRankings() {}

    static List<DpsStatVO> dps(List<DpsBuildVO> board, Function<DpsBuildVO, List<String>> codes,
        Map<String, String> names, Function<String, String> canonical) {
        Map<String, List<Double>> gains = new LinkedHashMap<>();
        Map<String, Integer> support = new LinkedHashMap<>();
        for (int index = 0; index < board.size(); index++) {
            DpsBuildVO row = board.get(index);
            int weight = board.size() - index;
            for (String code : codes.apply(row).stream().map(canonical).distinct().toList()) {
                gains.computeIfAbsent(code, ignored -> new ArrayList<>()).add(row.gainPercent());
                support.merge(code, weight, Integer::sum);
            }
        }
        return gains.entrySet().stream()
            .map(entry -> new DpsStatVO(entry.getKey(), names.getOrDefault(entry.getKey(), entry.getKey()),
                entry.getValue().size(),
                entry.getValue().stream().mapToDouble(Double::doubleValue).average().orElse(0)))
            .sorted(Comparator.<DpsStatVO>comparingInt(row -> support.get(row.code())).reversed()
                .thenComparing(Comparator.comparingDouble(DpsStatVO::meanGainPercent).reversed())
                .thenComparing(DpsStatVO::code))
            .limit(DISPLAY_LIMIT).toList();
    }

}
