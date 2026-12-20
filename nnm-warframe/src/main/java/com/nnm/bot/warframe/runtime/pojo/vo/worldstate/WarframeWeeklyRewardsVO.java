package com.nnm.bot.warframe.runtime.pojo.vo.worldstate;

import com.nnm.bot.core.plugin.annotation.CommandTextHidden;
import com.fasterxml.jackson.annotation.JsonPropertyDescription;
import java.util.List;

/** 仅包含各组当前生效的奖励，不传递任务和候选池。 */
public record WarframeWeeklyRewardsVO(@JsonPropertyDescription("本期奖励") List<GroupVO> groups,
    @JsonPropertyDescription("1999 日历 · 按游戏日期分组的可选奖励") List<GroupVO> calendarDays) {
    /** 同来源的奖励，轮次时间保留在来源内部。 */
    public record GroupVO(@JsonPropertyDescription("来源") String title,
        @JsonPropertyDescription("奖励") List<RewardVO> rewards) {
    }

    /** 楼层按难度分列，其他奖励不指定列。 */
    public record RewardVO(@JsonPropertyDescription("物品") String name, @CommandTextHidden String imageUrl,
        @JsonPropertyDescription("说明") String detail, @CommandTextHidden String difficulty,
        @CommandTextHidden boolean weapon, @CommandTextHidden String elementIconUrl,
        @JsonPropertyDescription("价格") List<WarframeWorldPriceVO> prices) {
    }
}
