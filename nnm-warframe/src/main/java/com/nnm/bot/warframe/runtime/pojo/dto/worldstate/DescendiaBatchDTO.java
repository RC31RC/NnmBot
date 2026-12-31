package com.nnm.bot.warframe.runtime.pojo.dto.worldstate;

import java.util.List;

/** 同一周的一组唯一楼层选择。确认时复核整组，不能只写其中一部分。 */
public record DescendiaBatchDTO(String week, List<DescendiaRewardSelectionDTO> selections) {
    /** 隔离预览期间的可变列表。 */
    public DescendiaBatchDTO {
        selections = List.copyOf(selections);
    }
}
