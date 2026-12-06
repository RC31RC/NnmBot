package com.nnm.bot.warframe.runtime.pojo.dto.market;

import com.nnm.bot.warframe.persistent.curated.pojo.dto.reference.WarframeMarketSearchTermDTO;
import com.nnm.bot.warframe.persistent.official.pojo.dto.record.WarframeOfficialNameDTO;

/**
 * 已按交易目录排序的商品及用于选中它的匹配依据。
 *
 * @param item 可交易商品
 * @param evidence 命中商品的候选词及来源
 */
public record WarframeMarketItemMatchDTO(WarframeOfficialNameDTO item, WarframeMarketSearchTermDTO evidence) {
}
