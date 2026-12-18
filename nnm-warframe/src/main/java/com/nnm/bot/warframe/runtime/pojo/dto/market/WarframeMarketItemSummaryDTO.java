package com.nnm.bot.warframe.runtime.pojo.dto.market;

import cn.hutool.core.text.CharSequenceUtil;
import com.fasterxml.jackson.annotation.JsonPropertyDescription;
import com.nnm.bot.warframe.runtime.pojo.dto.market.WarframeMarketItemDTO.WarframeMarketItemI18nDTO;

/** 市场物品的本地化名称、配图与交易规格。 */
public record WarframeMarketItemSummaryDTO(@JsonPropertyDescription("名称") String name,
    @JsonPropertyDescription("英文名称") String nameEn, @JsonPropertyDescription("市场标识") String slug,
    @JsonPropertyDescription("说明") String description, @JsonPropertyDescription("Wiki 链接") String wikiLink,
    @JsonPropertyDescription("图标") String icon, @JsonPropertyDescription("套装所需数量") Integer quantityInSet,
    @JsonPropertyDescription("杜卡德金币") Integer ducats, @JsonPropertyDescription("交易税") Integer tradingTax,
    @JsonPropertyDescription("最高等级") Integer maxRank, @JsonPropertyDescription("段位要求") Integer masteryRank,
    @JsonPropertyDescription("已入库") Boolean vaulted) {

    /**
     * 组装物品信息。
     *
     * @param item 当前物品或套装成员
     * @param description 已采纳 NNM 资料中的说明，可为空
     * @return 物品展示摘要
     */
    public static WarframeMarketItemSummaryDTO from(WarframeMarketItemDTO item, String description) {
        WarframeMarketItemI18nDTO chinese = item.i18n().get("zh-hans");
        WarframeMarketItemI18nDTO english = item.i18n().get("en");
        String englishName = english == null ? null : english.name();
        String name = CharSequenceUtil.firstNonBlank(chinese == null ? null : chinese.name(), englishName);
        String wikiLink = CharSequenceUtil.firstNonBlank(chinese == null ? null : chinese.wikiLink(),
            english == null ? null : english.wikiLink());
        String icon = CharSequenceUtil.firstNonBlank(chinese == null ? null : chinese.icon(),
            english == null ? null : english.icon(), chinese == null ? null : chinese.thumb(),
            english == null ? null : english.thumb());
        return new WarframeMarketItemSummaryDTO(name, englishName, item.slug(), description, wikiLink, icon,
            item.quantityInSet(), item.ducats(), item.tradingTax(), item.maxRank(), item.reqMasteryRank(),
            item.vaulted());
    }
}
