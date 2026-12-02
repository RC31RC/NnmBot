package com.nnm.bot.warframe.runtime.pojo.dto.market;

import java.util.List;

/** Warframe Market 的已关闭交易统计及市场平台。 */
public record WarframeMarketStatisticsDTO(String itemUrlName, String platform, List<MarketStatisticDTO> hours48,
    List<MarketStatisticDTO> days90) {
}
