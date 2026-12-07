package com.nnm.bot.warframe.runtime.pojo.dto.riven;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Map;

/** 一次提交的成品词条榜和后台续算状态，Redis 将两者原子发布为独立字段。 */
public record WarframeRivenMarketGuidancePublicationDTO(WarframeRivenMarketGuidanceDTO guidance, TrendDTO trend) {
    /** 到目前为止的收样水位、报价指纹、尚未凑足一批的新证据和词条得分。 */
    public record TrendDTO(Instant latestCreatedAt, Map<Long, Integer> quoteBands, EvidenceDTO pending,
        LocalDate scoredOn, SideDTO positive, SideDTO negative) {
    }

    /** 批次中不同挂牌的数量和各词条出现次数。 */
    public record EvidenceDTO(int offers, Map<String, Integer> positive, Map<String, Integer> negative) {
    }

    /** 正面或负面独立维护衰减得分和待确认的换位。 */
    public record SideDTO(Map<String, Double> scores, ChallengeDTO challenge) {
    }

    /** 候选词条连续超过当前榜单同一位置的有效批次。 */
    public record ChallengeDTO(int position, String candidate, int confirmations) {
    }
}
