package com.nnm.bot.warframe.runtime.pojo.query.riven;

import java.util.Set;

import static com.nnm.bot.warframe.runtime.constant.WarframeRivenAnalysisConstants.MAX_NEGATIVE_STATS;
import static com.nnm.bot.warframe.runtime.constant.WarframeRivenAnalysisConstants.MAX_POSITIVE_STATS;
import static com.nnm.bot.warframe.runtime.constant.WarframeRivenAnalysisConstants.MIN_POSITIVE_STATS;

/**
 * 确认武器和词条之后的外部资料查询。
 *
 * @param weaponEnglishName 已确认的具体武器变体英文名
 * @param weaponType 官方紫卡类别，用于区分跨类别同名词条
 * @param marketSlug 官方目录确认的市场紫卡家族标识
 * @param recommendationVariantNameEn 用于推荐查询的进阶变体英文名，没有进阶版时为空
 * @param positive 已核对的正词条编码
 * @param negative 已核对的负词条编码
 * @param rank 用于卡面数值计算的强化等级
 */
public record WarframeRivenInsightsQuery(String weaponEnglishName, String weaponType, String marketSlug,
    String recommendationVariantNameEn, Set<String> positive, Set<String> negative, Integer rank) {

    /**
     * 保留已经确认的武器与词条，将推断出的等级交给数值计算。
     *
     * @param observedRank 卡面读取或推断得到的等级，无法确认时为空
     * @return 更新强化等级后的查询
     */
    public WarframeRivenInsightsQuery withRank(Integer observedRank) {
        return new WarframeRivenInsightsQuery(weaponEnglishName, weaponType, marketSlug, recommendationVariantNameEn,
            positive, negative, observedRank);
    }

    /** @return 是否具备可比较的普通紫卡布局。 */
    public boolean hasLayout() {
        return positive.size() >= MIN_POSITIVE_STATS && positive.size() <= MAX_POSITIVE_STATS
            && negative.size() <= MAX_NEGATIVE_STATS;
    }
}
