package com.nnm.bot.warframe.persistent.curated.pojo.dto.worldstate;

import com.nnm.bot.warframe.persistent.curated.constant.WarframeCircuitRotationTrack;
import java.util.List;

/** 保存一周的候选及顺序。新增时版本为空，更新时提交读取到的乐观锁版本。 */
public record WarframeCircuitWeekDTO(WarframeCircuitRotationTrack track, int weekNumber, Long version,
    List<String> itemKeys) {
}
