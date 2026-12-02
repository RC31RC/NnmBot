package com.nnm.bot.core.group.port;

import com.nnm.bot.core.channel.constant.BotPlatform;
import com.nnm.bot.core.group.domain.BotGroupMember;
import com.nnm.bot.core.group.repository.BotGroupMemberRepository;
import java.util.Optional;
import org.springframework.stereotype.Component;

/** 将 OneBot 用户身份映射到群成员 OneBot 标识字段。 */
@Component
public class OneBotMemberIdentityAdapter implements BotGroupMemberIdentityAdapter {

    @Override
    public BotPlatform platform() {
        return BotPlatform.ONEBOT;
    }

    @Override
    public Optional<BotGroupMember> find(BotGroupMemberRepository repository, long groupId, String platformUserId) {
        return repository.findByGroupIdAndQqId(groupId, platformUserId);
    }

    @Override
    public String identity(BotGroupMember member) {
        return member.getQqId();
    }

    @Override
    public void assign(BotGroupMember member, String platformUserId) {
        member.setQqId(platformUserId);
    }

    @Override
    public void clear(BotGroupMember member) {
        member.setQqId(null);
        member.setQqBoundAt(null);
    }
}
