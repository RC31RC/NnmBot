package com.nnm.bot.core.group.event;

/** 通知业务模块在成员删除事务中清理关联数据。 */
public record BotGroupMemberDeletingEvent(long groupId, long memberId) {
}
