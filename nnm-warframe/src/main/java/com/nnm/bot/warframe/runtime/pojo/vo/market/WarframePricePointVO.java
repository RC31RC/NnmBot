package com.nnm.bot.warframe.runtime.pojo.vo.market;

import java.math.BigDecimal;
import java.time.Instant;

/** 上游成交桶或本地挂牌采样日的价格点，缺失的价格保持为空。 */
public record WarframePricePointVO(Instant time, BigDecimal average, BigDecimal median) {
}
