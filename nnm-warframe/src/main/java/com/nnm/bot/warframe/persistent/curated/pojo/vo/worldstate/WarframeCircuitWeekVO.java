package com.nnm.bot.warframe.persistent.curated.pojo.vo.worldstate;

import com.nnm.bot.warframe.persistent.curated.constant.WarframeCircuitRotationTrack;
import java.time.Instant;
import java.util.List;

/** 社区时间线的一周。预计日期以官方正在生效的轮次为起点。 */
public record WarframeCircuitWeekVO(WarframeCircuitRotationTrack track, int weekNumber, long version,
    List<ChoiceVO> choices, boolean current, Instant expectedStart) {

    /** 可编辑的官方物品身份、已采纳的名称和可用配图。 */
    public record ChoiceVO(String key, String name, String englishName, String imageUrl) {
    }
}
