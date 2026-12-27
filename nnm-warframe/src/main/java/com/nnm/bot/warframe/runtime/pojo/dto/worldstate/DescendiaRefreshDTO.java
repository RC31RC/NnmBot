package com.nnm.bot.warframe.runtime.pojo.dto.worldstate;

import com.nnm.bot.warframe.runtime.constant.WikiRefreshStatus;

/** 按楼层和难度统计实际可展示的上报与人工结果，不把候选计入已知奖励。 */
public record DescendiaRefreshDTO(WikiRefreshStatus status, boolean reportChanged, int reported, int confirmed) {
}
