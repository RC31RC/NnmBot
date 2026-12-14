package com.nnm.bot.warframe.runtime.pojo.dto.market;

import java.math.BigDecimal;

/** 同一规格和等级在完整成交窗口内的最低价、成交加权均价和成交量。 */
public record WarframeMarketTradeMetricsDTO(BigDecimal minimum, BigDecimal weightedAverage, long volume) {
}
