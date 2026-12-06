package com.nnm.bot.core.group.port;

import com.nnm.bot.core.channel.constant.BotPlatform;
import com.nnm.bot.core.group.domain.BotGroupMember;
import com.nnm.bot.core.group.repository.BotGroupMemberRepository;
import java.util.Optional;
import org.springframework.stereotype.Component;

/** 将 QQ 官方用户身份映射到群成员 OpenID 字段。 */
@Component
public class QqOfficialMemberIdentityAdapter implements BotGroupMemberIdentityAdapter {

    /**
     * 提供该实现适用的机器人渠道平台。
     *
     * @return 该实现适用的机器人渠道平台
     */
    @Override
    public BotPlatform platform() {
        return BotPlatform.QQ_OFFICIAL;
    }

    /**
     * 查找QQ 官方成员身份适配器。
     *
     * @param botGroupMemberRepository 机器人业务群成员仓储
     * @param groupId 群组标识
     * @param platformUserId 平台用户标识
     * @return 匹配到的结果，找不到时为空
     */
    @Override
    public Optional<BotGroupMember> find(BotGroupMemberRepository botGroupMemberRepository, long groupId,
        String platformUserId) {
        return botGroupMemberRepository.findByGroupIdAndMemberOpenid(groupId, platformUserId);
    }

    /**
     * 提供用于识别同一对象的业务身份。
     *
     * @param member 成员
     * @return 用于识别同一对象的业务身份
     */
    @Override
    public String identity(BotGroupMember member) {
        return member.getMemberOpenid();
    }

    /**
     * 处理{@code assign}相关状态。
     *
     * @param member 成员
     * @param platformUserId 平台用户标识
     */
    @Override
    public void assign(BotGroupMember member, String platformUserId) {
        member.setMemberOpenid(platformUserId);
    }

    /**
     * 清除QQ 官方成员身份适配器。
     *
     * @param member 成员
     */
    @Override
    public void clear(BotGroupMember member) {
        member.setMemberOpenid(null);
    }
}
