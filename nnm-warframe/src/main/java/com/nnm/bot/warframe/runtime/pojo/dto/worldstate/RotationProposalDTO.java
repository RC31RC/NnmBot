package com.nnm.bot.warframe.runtime.pojo.dto.worldstate;

/** 本轮待确认的业务选择及其可读说明。确认只使用已核验的选择，不再解析确认人的输入。 */
public record RotationProposalDTO<T>(T selection, String description) {
}
