package com.nnm.bot.admin.pojo.dto.bot.scope;

/** 按作用域统计的成员总数，未返回的作用域没有成员。 */
public record BotScopeMemberCountDTO(Long scopeId, Long memberCount) {
}
