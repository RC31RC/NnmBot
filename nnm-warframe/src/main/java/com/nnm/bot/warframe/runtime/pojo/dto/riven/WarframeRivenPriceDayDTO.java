package com.nnm.bot.warframe.runtime.pojo.dto.riven;

import java.math.BigDecimal;

/** 一次低价窗口的中位数和样本数，报价不足时价格为空。 */
public record WarframeRivenPriceDayDTO(BigDecimal price, int sampleCount) {
}
