package com.nnm.bot.warframe.runtime.pojo.dto.riven;

import java.util.List;

/** 合并后的有效挂牌及选词、重排各自的白金下限。 */
public record WarframeRivenMarketSampleDTO(boolean complete, int priceFloor, int reorderPriceFloor,
    List<WarframeRivenMarketListingDTO> allListings, List<WarframeRivenMarketListingDTO> listings) {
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
