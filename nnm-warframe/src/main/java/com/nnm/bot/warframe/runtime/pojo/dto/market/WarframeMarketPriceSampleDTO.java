package com.nnm.bot.warframe.runtime.pojo.dto.market;

import java.time.Instant;
import java.time.LocalDate;

/** 榜单分别保留七个完整 UTC 成交日和北京时间当天的统计。失败只更新尝试时刻，成功时刻用于每日补采。 */
public record WarframeMarketPriceSampleDTO(Instant attemptedAt, Instant sampledAt, LocalDate windowEnd, WarframeMarketTradeMetricsDTO base,
    WarframeMarketTradeMetricsDTO max, LocalDate tradeDate, WarframeMarketTradeMetricsDTO todayBase,
    WarframeMarketTradeMetricsDTO todayMax) {
}
