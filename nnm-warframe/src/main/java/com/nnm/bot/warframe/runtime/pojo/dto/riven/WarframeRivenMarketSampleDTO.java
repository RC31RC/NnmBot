package com.nnm.bot.warframe.runtime.pojo.dto.riven;

import java.util.List;

/** Redis 中保留选词挂牌、两阶段各自的白金下限及两个查询窗口是否都取得。 */
public record WarframeRivenMarketSampleDTO(boolean complete, int priceFloor, int reorderPriceFloor,
    List<WarframeRivenMarketListingDTO> listings) {
    /**
     * 从已取得的选词挂牌中取价格更高的部分，以便比较前五的次序。
     *
     * @return 达到重排价格下限的挂牌
     */
    public List<WarframeRivenMarketListingDTO> reorderListings() {
        if (reorderPriceFloor == priceFloor)
            return listings;
        return listings.stream().filter(row -> row.price() >= reorderPriceFloor).toList();
    }
}
