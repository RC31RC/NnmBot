package com.nnm.bot.warframe.runtime.pojo.dto.worldstate;

/** 文字申请仅携带楼层、难度及名称，奖品标识与数量来自官方奖池。 */
public record DescendiaEntryDTO(int floor, String difficulty, String name) {
}
