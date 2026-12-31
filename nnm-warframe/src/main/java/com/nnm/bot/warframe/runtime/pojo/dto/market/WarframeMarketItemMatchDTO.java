package com.nnm.bot.warframe.runtime.pojo.dto.market;

import cn.hutool.core.text.CharSequenceUtil;
import com.nnm.bot.warframe.persistent.curated.pojo.dto.reference.WarframeMarketSearchTermDTO;
import com.nnm.bot.warframe.persistent.official.pojo.dto.record.WarframeOfficialNameDTO;

/**
 * 已按交易目录排序的商品及用于选中它的匹配依据。
 *
 * @param item 可交易商品
 * @param evidence 命中商品的候选词及来源
 */
public record WarframeMarketItemMatchDTO(WarframeOfficialNameDTO item, WarframeMarketSearchTermDTO evidence) {
    /** 回发市场目录的唯一商品键，避免用同一个简称再次选品。 */
    public String productSlug() {
        return CharSequenceUtil.blankToDefault(item.marketSlug(), item.bkey());
    }

    /** 菜单展示中文优先，缺少译名时仍保留可辨认的商品名。 */
    public String displayName() {
        return CharSequenceUtil.blankToDefault(item.localizedName(),
            CharSequenceUtil.blankToDefault(item.officialName(), productSlug()));
    }
}
