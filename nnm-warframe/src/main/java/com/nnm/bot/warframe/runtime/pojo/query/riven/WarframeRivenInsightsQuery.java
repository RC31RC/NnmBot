package com.nnm.bot.warframe.runtime.pojo.query.riven;

import cn.hutool.core.text.CharSequenceUtil;
import com.nnm.bot.warframe.persistent.official.pojo.dto.upgrades.WarframeRivenFamilyDTO;
import com.nnm.bot.warframe.persistent.official.pojo.dto.upgrades.WarframeRivenWeaponDTO;
import com.nnm.bot.warframe.runtime.constant.WarframeRivenStatType;

/**
 * 已确认武器的推荐资料查询，独立于玩家卡片的词条和等级。
 *
 * @param weaponEnglishName 市场族的代表武器英文名
 * @param statType 已确认的紫卡参数类别，用于区分跨类别同名词条
 * @param marketSlug 官方目录确认的市场紫卡家族标识
 * @param recommendationVariantNameEn RivenLens 需要严格匹配的进阶版英文名，没有进阶版时为空
 */
public record WarframeRivenInsightsQuery(String weaponEnglishName, WarframeRivenStatType statType, String marketSlug,
    String recommendationVariantNameEn) {

    /** 同族只使用一个 WM 榜。无进阶版时也固定名称，复用代表武器的已有 Redis 历史。 */
    public static WarframeRivenInsightsQuery forMarketFamily(WarframeRivenFamilyDTO family,
        WarframeRivenStatType statType, String variant) {
        if (family == null)
            return new WarframeRivenInsightsQuery(null, statType, null, null);
        String name = CharSequenceUtil.isNotBlank(variant) ? variant
            : family.compatible().stream().map(WarframeRivenWeaponDTO::nameEn).filter(CharSequenceUtil::isNotBlank)
                .min(String::compareTo).orElse(family.selected().nameEn());
        return new WarframeRivenInsightsQuery(name, statType, family.marketSlug(), variant);
    }
}
