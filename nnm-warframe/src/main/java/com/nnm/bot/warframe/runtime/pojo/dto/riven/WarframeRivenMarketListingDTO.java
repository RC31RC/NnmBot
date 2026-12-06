package com.nnm.bot.warframe.runtime.pojo.dto.riven;

import java.time.Instant;
import java.util.Set;

/** 已确认身份且处于采样窗口的直售挂牌，仅保留排名所需字段。 */
public record WarframeRivenMarketListingDTO(String id, int price, Set<String> positive, Set<String> negative,
    Instant createdAt) {
}
