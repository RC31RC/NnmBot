package com.nnm.bot.warframe.runtime.pojo.vo.market;

import com.nnm.bot.core.plugin.annotation.CommandTextHidden;
import com.nnm.bot.core.plugin.annotation.CommandTextInline;
import com.fasterxml.jackson.annotation.JsonPropertyDescription;
import java.util.List;

/** 同一统计口径下的一页装备或紫卡行情排名。 */
public record WarframeRankingVO(@JsonPropertyDescription("榜单") String title, String metric, String latestMetric,
    @JsonPropertyDescription("页码") int page, @JsonPropertyDescription("总页数") int totalPages,
    @JsonPropertyDescription("榜单") List<EntryVO> entries, @JsonPropertyDescription("说明") String notice) {

    /** 主列为白金价格，附列按榜单展示成交量或本轮低价挂牌中位数。 */
    @CommandTextInline
    public record EntryVO(@JsonPropertyDescription("排名") int rank, @JsonPropertyDescription("名称") String name,
        @CommandTextHidden String iconUrl, @JsonPropertyDescription("排行数值") String value,
        @JsonPropertyDescription("补充数据") String latest) {
    }
}
