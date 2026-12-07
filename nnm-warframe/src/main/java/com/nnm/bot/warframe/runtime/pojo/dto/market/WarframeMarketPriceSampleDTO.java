package com.nnm.bot.warframe.runtime.pojo.dto.market;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

/** 榜单只持久化价格摘要，接口失败时保留最近成功价格及其日期。 */
public record WarframeMarketPriceSampleDTO(Instant attemptedAt, LocalDate windowEnd, BigDecimal price, long volume) {
}
