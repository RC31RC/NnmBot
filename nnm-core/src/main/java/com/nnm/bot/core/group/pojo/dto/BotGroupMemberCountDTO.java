package com.nnm.bot.core.group.pojo.dto;

/** 群管理列表使用的成员总数，包含已停用的成员。 */
public record BotGroupMemberCountDTO(Long groupId, long memberCount) {
}
