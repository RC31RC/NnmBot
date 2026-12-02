package com.nnm.bot.warframe.runtime.pojo.query.market;

import com.nnm.bot.warframe.runtime.constant.WarframeMarketConstants.TrendWindow;

/** 已解析商品身份、统计窗口及强化等级选项。 */
public record WarframeMarketProductTrendQuery(String slug, boolean maxRank, TrendWindow window) {
}
