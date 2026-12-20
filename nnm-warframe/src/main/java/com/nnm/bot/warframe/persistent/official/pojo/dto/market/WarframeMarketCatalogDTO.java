package com.nnm.bot.warframe.persistent.official.pojo.dto.market;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** 同一版市场目录的轻量投影，按物品 ID 查杜卡德及按原始顺序构建排行。 */
public record WarframeMarketCatalogDTO(List<ProductDTO> products, Map<String, ProductDTO> byId) {
    /** 保留分类和展示必需的字段，不持有商品子表或原始 JSON。 */
    public record ProductDTO(String slug, String name, String englishName, String iconUrl, String gameItemUniqueName,
        Set<String> tags, List<String> subtypes, BigDecimal maxRank) {
    }
}
