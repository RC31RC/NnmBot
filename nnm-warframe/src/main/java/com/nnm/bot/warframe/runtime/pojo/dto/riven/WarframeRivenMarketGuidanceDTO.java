package com.nnm.bot.warframe.runtime.pojo.dto.riven;

import java.util.List;

/** 市场每日热门榜，保存后台计算后的词条编码及其采样说明。 */
public record WarframeRivenMarketGuidanceDTO(List<String> positive, List<String> negative, String notice) {
}
