package com.nnm.bot.warframe.runtime.pojo.dto.riven;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Map;

/** 一次提交的成品词条榜和后台续算状态，Redis 将两者原子发布为独立字段。 */
public record WarframeRivenMarketGuidancePublicationDTO(WarframeRivenMarketGuidanceDTO guidance, TrendDTO trend) {
    /** 排名口径与两侧得分、收样水位、报价指纹及待计票证据一起发布。口径缺失时等待完整样本重建。 */
    public record TrendDTO(Instant latestCreatedAt, Map<Long, Integer> quoteBands, EvidenceDTO pending,
        LocalDate scoredOn, SideDTO positive, SideDTO negative, Integer rankingRevision) {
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
