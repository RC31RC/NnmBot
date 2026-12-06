package com.nnm.bot.warframe.persistent.official.pojo.dto.snapshot;

import java.util.List;
import java.util.Set;

/** 官方预览的分类跨页选择及单项覆盖；类别使用冻结差异的 ADDED/CHANGED/REMOVED。 */
public record WarframeOfficialApplyDTO(List<WarframeOfficialRecordSelectionDTO> changes,
    Set<WarframeOfficialFileCategoryDTO> allGroups, List<WarframeOfficialRecordSelectionDTO> excluded) {
    /**
     * 构造Warframe官方采纳DTO并初始化随结果传递的数据。
     *
     * @param changes 变更
     * @param allGroups 全部群组集合
     * @param excluded {@code excluded}
     */
    public WarframeOfficialApplyDTO {
        changes = changes == null ? List.of() : List.copyOf(changes);
        allGroups = allGroups == null ? Set.of() : Set.copyOf(allGroups);
        excluded = excluded == null ? List.of() : List.copyOf(excluded);
    }
}
