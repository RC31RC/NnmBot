package com.nnm.bot.warframe.runtime.pojo.dto.riven;

import java.time.Instant;
import java.util.Set;

/** 已确认身份且处于采样窗口的直售挂牌，卖家指纹仅供本轮统计去重，身份缺失时为空。 */
public record WarframeRivenMarketListingDTO(String id, int price, Set<String> positive, Set<String> negative,
    Instant createdAt, Long sellerFingerprint) {
}
