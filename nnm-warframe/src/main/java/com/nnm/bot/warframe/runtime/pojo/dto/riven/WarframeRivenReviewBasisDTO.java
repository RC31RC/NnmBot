package com.nnm.bot.warframe.runtime.pojo.dto.riven;

import com.nnm.bot.warframe.runtime.pojo.dto.riven.WarframeRivenMarketReportDTO.StatisticsDTO;
import java.util.List;
import java.util.Map;

/** 仅向已授权核验轮次提供原榜与该类武器的合法词条，避免把上次人工结果当成市场证据。 */
public record WarframeRivenReviewBasisDTO(String slug, String round, String previous,
    WarframeRivenMarketGuidanceDTO market, Map<String, String> positive, Map<String, String> negative,
    List<String> combinedElements, StatisticsDTO statistics) {
    /** 按市场家族归并变体，保留官方参数类别供插件选择范围。 */
    public record FamilyDTO(List<String> names, String type) {
    }

    /** 单次读取的市场发布日及成品榜，不包含逐单数据和趋势状态。 */
    public record SnapshotDTO(String round, WarframeRivenMarketGuidanceDTO market, StatisticsDTO statistics) {
    }
}
