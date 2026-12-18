package com.nnm.bot.warframe.persistent.official.service.market;

import com.nnm.bot.warframe.persistent.official.pojo.dto.market.WarframeMarketCatalogDTO;

/** 按已采纳的数据版本共享市场目录。 */
public interface WarframeMarketCatalogService {
    /** 返回本次读取对应的不可变目录。 */
    WarframeMarketCatalogDTO current();
}
