package com.nnm.bot.warframe.runtime.pojo.query.riven;

import com.nnm.bot.warframe.runtime.constant.WarframeRivenStatType;

/**
 * 已确认武器的推荐资料查询，独立于玩家卡片的词条和等级。
 *
 * @param weaponEnglishName 已确认的具体武器变体英文名
 * @param statType 已确认的紫卡参数类别，用于区分跨类别同名词条
 * @param marketSlug 官方目录确认的市场紫卡家族标识
 * @param recommendationVariantNameEn 用于推荐查询的进阶变体英文名，没有进阶版时为空
 */
public record WarframeRivenInsightsQuery(String weaponEnglishName, WarframeRivenStatType statType, String marketSlug,
    String recommendationVariantNameEn) {
}
