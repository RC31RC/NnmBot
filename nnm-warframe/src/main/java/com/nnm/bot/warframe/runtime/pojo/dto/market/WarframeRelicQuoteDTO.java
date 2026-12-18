package com.nnm.bot.warframe.runtime.pojo.dto.market;

import java.math.BigDecimal;

/** 遗物单件奖励的行情，缺少昨日成交时仍保留目录金币和图标。 */
public record WarframeRelicQuoteDTO(String iconUrl, Integer ducats, BigDecimal price, BigDecimal ratio) {
}
