package com.nnm.bot.warframe.persistent.official.pojo.dto.record;

import com.nnm.bot.warframe.normalization.WarframeNameNormalizer;

/** 独立数据集的不可变名称投影，不持有 JPA 实体或完整资料树。 */
public record WarframeOfficialNameDTO(Long databaseId, String bkey, String domainCode, String officialName,
    String localizedName, String parentName, String productCategory, String wikiSlug, String marketSlug) {
    /** 内部路径尾段和搜索扩展词不能作为玩家可见的正式身份。 */
    public boolean matchesPublicName(String key) {
        return !key.isEmpty() && (key.equals(WarframeNameNormalizer.item(officialName))
            || key.equals(WarframeNameNormalizer.item(localizedName)));
    }
}
