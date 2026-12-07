package com.nnm.bot.warframe.runtime.pojo.query.market;

import com.nnm.bot.warframe.runtime.constant.WarframeRankingCategory;

/** 排行榜的统计类别、页码和排序方向。 */
public record WarframeRankingQuery(WarframeRankingCategory category, int page, boolean ascending) {
}
