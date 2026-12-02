package com.nnm.bot.admin.service.bot.group;

import com.nnm.bot.core.channel.model.BotDiscoveredMember;
import java.util.List;

/** 将 OneBot 成员资料写入已有逻辑群组，保留其他平台身份和积分。 */
public interface BotGroupMemberSyncService {

    /** 通过本节点在线的 OneBot 实例刷新已绑定的群组成员。 */
    void refreshConnectedOneBotGroups();

    /**
     * 同步 OneBot 返回的成员，完整名单缺席的成员会停用，已有成员的停用状态会保留。
     *
     * @param groupId 逻辑群组 ID。
     * @param discoveredMembers 本轮返回的成员。
     * @param membersComplete 渠道是否确认这是完整名单。
     */
    void synchronize(long groupId, List<BotDiscoveredMember> discoveredMembers, boolean membersComplete);

    /**
     * 根据入群事件启用成员，沿用已有身份和积分。
     *
     * @param groupId 逻辑群组 ID。
     * @param qqId 入群者的 QQ 号。
     */
    void memberJoined(long groupId, String qqId);

    /**
     * 根据离群事件停用成员，保留关联身份和积分账目。
     *
     * @param groupId 逻辑群组 ID。
     * @param platformUserId 离群者的 QQ 号。
     */
    void remove(long groupId, String platformUserId);
}
