package com.nnm.bot.warframe.persistent.official.pojo.dto.snapshot;

import java.util.Map;
import java.util.Set;

/** 过滤已采纳差异后新冻结的剩余审核状态。 */
public record OfficialFilteredChangesDTO(String objectKey, Map<String, Integer> remainingCounts,
    Map<String, Map<String, Integer>> remainingFileCounts, Set<String> remainingPaths, Set<String> selectedPaths,
    int matchedSelections) {
    /**
     * 构造官方{@code Filtered}变更DTO并初始化随结果传递的数据。
     *
     * @param objectKey 对象键
     * @param remainingCounts {@code remaining}数量统计
     * @param remainingFileCounts {@code remaining}文件数量统计
     * @param remainingPaths {@code remainingPaths}
     * @param selectedPaths 已选{@code Paths}
     * @param matchedSelections 已命中{@code Selections}
     */
    public OfficialFilteredChangesDTO {
        remainingCounts = Map.copyOf(remainingCounts);
        remainingFileCounts = new OfficialChangeCountsDTO(remainingFileCounts).files();
        remainingPaths = Set.copyOf(remainingPaths);
        selectedPaths = Set.copyOf(selectedPaths);
    }
}
