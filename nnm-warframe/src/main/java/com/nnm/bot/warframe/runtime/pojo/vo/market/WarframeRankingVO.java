package com.nnm.bot.warframe.runtime.pojo.vo.market;

import com.nnm.bot.core.plugin.annotation.CommandTextHidden;
import com.nnm.bot.core.plugin.annotation.CommandTextInline;
import com.fasterxml.jackson.annotation.JsonPropertyDescription;
import java.util.List;

/** 同一统计口径下的一页装备或紫卡行情排名。 */
public record WarframeRankingVO(@JsonPropertyDescription("榜单") String title, String firstMetric, String secondMetric,
    @JsonPropertyDescription("排序") String sortLabel, @CommandTextHidden String highlightedMetric,
    boolean showVolume, @CommandTextHidden boolean riven,
    @JsonPropertyDescription("页码") int page, @JsonPropertyDescription("总页数") int totalPages,
    @JsonPropertyDescription("榜单") List<GroupVO> groups, @JsonPropertyDescription("说明") String notice,
    @CommandTextHidden String platinumIcon, @CommandTextHidden String headerImageUrl,
    @CommandTextHidden String rankingCategory) {

    /** 综合榜按类别分组，单类和全部商品榜使用一个分页分组。 */
    @CommandTextInline
    public record GroupVO(@JsonPropertyDescription("分类") String label,
        @JsonPropertyDescription("物品") List<EntryVO> entries) {
    }

    /** 名次为当前范围内的全榜位置，普通榜按需附上成交量。 */
    @CommandTextInline
    public record EntryVO(@JsonPropertyDescription("名次") int position,
        @JsonPropertyDescription("名称") String name, @CommandTextHidden String iconUrl,
        @JsonPropertyDescription("第一列价格") String firstPrice, @JsonPropertyDescription("第二列价格") String secondPrice,
        @JsonPropertyDescription("成交量") Long volume) {
    }
}
