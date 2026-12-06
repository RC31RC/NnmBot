package com.nnm.bot.warframe.runtime.service.riven.impl;

import com.nnm.bot.warframe.runtime.pojo.dto.riven.WarframeRivenDpsSnapshotDTO.BuildDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.riven.WarframeRivenDpsSnapshotDTO.StatDTO;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

/** 按配装榜的名次权重计算各词条的支持度。 */
final class WarframeRivenStatRankings {
    static final int DISPLAY_LIMIT = 5;

    /** 此类型通过静态成员使用，无需创建实例。 */
    private WarframeRivenStatRankings() {}

    /**
     * 返回符合当前条件的DPS集合。
     *
     * @param board 榜单
     * @param codes 编码集合
     * @param canonical 规范
     * @return 匹配到的属性DTO列表
     */
    static List<StatDTO> dps(List<BuildDTO> board, Function<BuildDTO, List<String>> codes,
        Function<String, String> canonical) {
        Map<String, List<Double>> gains = new LinkedHashMap<>();
        Map<String, Integer> support = new LinkedHashMap<>();
        for (int index = 0; index < board.size(); index++) {
            BuildDTO row = board.get(index);
            int weight = board.size() - index;
            for (String code : codes.apply(row).stream().map(canonical).distinct().toList()) {
                gains.computeIfAbsent(code, ignored -> new ArrayList<>()).add(row.gainPercent());
                support.merge(code, weight, Integer::sum);
            }
        }
        return gains.entrySet().stream()
            .map(entry -> new StatDTO(entry.getKey(), entry.getValue().size(),
                entry.getValue().stream().mapToDouble(Double::doubleValue).average().orElse(0)))
            .sorted(Comparator.<StatDTO>comparingInt(row -> support.get(row.code())).reversed()
                .thenComparing(Comparator.comparingDouble(StatDTO::meanGainPercent).reversed())
                .thenComparing(StatDTO::code))
            .limit(DISPLAY_LIMIT).toList();
    }

}
