package com.nnm.bot.warframe.runtime.pojo.query.riven;

import java.util.Set;

/**
 * 确认武器和词条之后的外部资料查询。
 *
 * @param marketSlug 已确认的 WM 拍卖武器族标识
 * @param weaponEnglishName 已确认的具体武器变体英文名
 * @param weaponType 官方紫卡类别，用于区分跨类别同名词条
 * @param positive 已核对的正词条编码
 * @param negative 已核对的负词条编码
 * @param rank 用于数值及同属性报价比较的卡片等级
 */
public record WarframeRivenInsightsQuery(String marketSlug, String weaponEnglishName, String weaponType,
    Set<String> positive, Set<String> negative, Integer rank) {

    /** @return 是否具备可比较的普通紫卡布局。 */
    public boolean hasLayout() {
        return (positive.size() == 2 || positive.size() == 3) && negative.size() <= 1;
    }
}
