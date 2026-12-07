package com.nnm.bot.warframe.runtime.pojo.dto.riven;

import java.time.LocalDate;
import java.util.Map;

/** 同一已发布窗口的每日低价中位数和后台结算的七日摘要。 */
public record WarframeRivenPriceHistoryDTO(Map<LocalDate, WarframeRivenPriceDayDTO> samples,
    WarframeRivenPriceSummaryDTO summary) {
}
