package com.nnm.bot.core.group.port;

/** 合并两个逻辑成员时，重写业务模块持有的成员引用。 */
public interface BotGroupMemberMergeHandler {

    /**
     * 合并{@code References}。
     *
     * @param groupId 群组标识
     * @param sourceMemberId 来源群成员标识
     * @param targetMemberId 目标群成员标识
     */
    void mergeReferences(long groupId, long sourceMemberId, long targetMemberId);
}
