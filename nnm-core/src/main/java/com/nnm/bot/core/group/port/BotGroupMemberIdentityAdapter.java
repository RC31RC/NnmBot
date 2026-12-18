package com.nnm.bot.core.group.port;

import com.nnm.bot.core.channel.constant.BotPlatform;
import com.nnm.bot.core.group.domain.BotGroupMember;
import com.nnm.bot.core.group.service.BotGroupMemberService;
import java.util.Optional;

/** 将一个平台身份映射到逻辑群组的成员记录。 */
public interface BotGroupMemberIdentityAdapter {

    /**
     * 提供该实现适用的机器人渠道平台。
     *
     * @return 该实现适用的机器人渠道平台
     */
    BotPlatform platform();

    /**
     * 查找机器人业务群成员身份适配器。
     *
     * @param botGroupMemberService 群成员查询服务
     * @param groupId 群组标识
     * @param platformUserId 平台用户标识
     * @return 匹配到的结果，找不到时为空
     */
    Optional<BotGroupMember> find(BotGroupMemberService botGroupMemberService, long groupId,
        String platformUserId);

    /**
     * 提供用于识别同一对象的业务身份。
     *
     * @param member 成员
     * @return 用于识别同一对象的业务身份
     */
    String identity(BotGroupMember member);

    /**
     * 处理{@code assign}相关状态。
     *
     * @param member 成员
     * @param platformUserId 平台用户标识
     */
    void assign(BotGroupMember member, String platformUserId);

    /**
     * 清除机器人业务群成员身份适配器。
     *
     * @param member 成员
     */
    void clear(BotGroupMember member);
}
