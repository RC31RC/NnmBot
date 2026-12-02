package com.nnm.bot.warframe.runtime.pojo.dto.riven;

import java.time.Instant;
import java.util.List;

/** 经过武器、洗练次数和订单状态核验的公开一口价。 */
public record WarframeRivenPriceSampleDTO(Instant observedAt, List<Integer> prices) {
}
