package com.nnm.bot.warframe.runtime.pojo.dto.vendor;

import java.math.BigDecimal;
import java.time.Instant;

/** 本周单一商品的单种材料修正。amount 为空时撤销该项修正。 */
public record WeeklyVendorPriceDTO(Instant expiry, String offerKey, String currencyKey, BigDecimal amount) {
}
