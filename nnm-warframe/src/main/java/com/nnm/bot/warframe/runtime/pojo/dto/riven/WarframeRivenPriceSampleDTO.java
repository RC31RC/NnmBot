package com.nnm.bot.warframe.runtime.pojo.dto.riven;

import java.time.Instant;
import java.util.List;

/** 经业务校验的公开一口价，按价格从低到高排序。 */
public record WarframeRivenPriceSampleDTO(Instant observedAt, List<Integer> prices) {
    /**
     * 统一采样的低价顺序，后续计算直接截取低价窗口。
     *
     * @param observedAt 挂牌观测时间。
     * @param prices 通过校验的正数报价。
     */
    public WarframeRivenPriceSampleDTO {
        prices = prices.stream().sorted().toList();
    }
}
