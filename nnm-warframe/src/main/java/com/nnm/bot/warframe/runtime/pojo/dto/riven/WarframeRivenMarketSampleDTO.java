package com.nnm.bot.warframe.runtime.pojo.dto.riven;

import java.time.Instant;
import java.util.List;
import java.util.Set;

/** WM 同平台、同查询条件下的一批公开一口价挂单样本。 */
public record WarframeRivenMarketSampleDTO(String platform, Instant observedAt, int upstreamCount,
    List<ListingDTO> listings) {
    /** 已验证武器身份的挂单，只保留分析需要的字段。 */
    public record ListingDTO(String id, int price, Integer rank, Integer rerolls, Set<String> positives,
        Set<String> negatives) {
    }
}
