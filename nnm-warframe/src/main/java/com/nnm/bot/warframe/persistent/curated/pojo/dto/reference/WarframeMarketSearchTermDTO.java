package com.nnm.bot.warframe.persistent.curated.pojo.dto.reference;

import com.nnm.bot.warframe.persistent.curated.constant.WarframeItemMatchSource;

/**
 * 带来源的市场查询候选词。
 *
 * @param text 用于匹配商品目录的名称或标识
 * @param source 原文、别名或名称解析产生的依据
 */
public record WarframeMarketSearchTermDTO(String text, WarframeItemMatchSource source) {
}
