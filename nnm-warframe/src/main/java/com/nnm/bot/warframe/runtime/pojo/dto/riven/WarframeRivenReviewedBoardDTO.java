package com.nnm.bot.warframe.runtime.pojo.dto.riven;

import java.time.Instant;

/** 共享展示榜只存成品、接续任务核对回执的操作编号及对外展示的核验时间。 */
public record WarframeRivenReviewedBoardDTO(WarframeRivenMarketGuidanceDTO board, String operation,
    Instant reviewedAt) {
}
