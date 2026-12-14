package com.nnm.bot.warframe.runtime.pojo.query.market;

import com.nnm.bot.warframe.runtime.constant.WarframeRankingCategory;
import com.nnm.bot.warframe.runtime.constant.WarframeRankingOptions.Metric;
import com.nnm.bot.warframe.runtime.constant.WarframeRankingOptions.Period;
import com.nnm.bot.warframe.runtime.constant.WarframeRankingOptions.Rank;

/** 排行的物品范围、统计时段、排序、强化等级及分页条件。 */
public record WarframeRankingQuery(WarframeRankingCategory category, Metric metric, Period period, Rank rank, int page,
    boolean ascending, boolean all) {
}
