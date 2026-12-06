package com.nnm.bot.warframe.runtime.pojo.dto.riven;

import com.nnm.bot.warframe.runtime.rawdata.riven.RivenLensGuidanceRawData.ProfileRawData;

/** 已核实的武器推荐快照，资料暂缺时使用短缓存。 */
public record WarframeRivenLensSnapshotDTO(ProfileRawData profile) {
}
