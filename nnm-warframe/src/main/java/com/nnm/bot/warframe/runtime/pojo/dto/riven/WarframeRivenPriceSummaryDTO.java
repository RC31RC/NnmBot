package com.nnm.bot.warframe.runtime.pojo.dto.riven;

import java.math.BigDecimal;
import java.time.LocalDate;

/** 日刷新发布的价格榜摘要，窗口截至本次采样日，均值使用窗口内已有报价的日中位数。 */
public record WarframeRivenPriceSummaryDTO(LocalDate windowEnd, BigDecimal sevenDayAverage, BigDecimal latestMedian) {
}
