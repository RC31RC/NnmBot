package com.nnm.bot.core.plugin.execution;

import com.nnm.bot.core.channel.topology.BotTopologySnapshot.Binding;
import com.nnm.bot.core.channel.topology.BotTopologySnapshot.Group;
import com.nnm.bot.core.group.domain.BotGroupMember;
import com.nnm.bot.core.group.service.BotGroupCommandContext;
import java.time.LocalDateTime;
import java.util.List;

/** 一次消息执行的只读视图；异步调用显式携带，写操作仍在自己的事务里读取权威数据。 */
public record CommandExecutionContext(Group groupView, Binding bindingView, List<Binding> bindings, Member member) {
    /**
     * 初始化命令执行上下文持有的状态与依赖。
     *
     * @param groupView 组展示视图
     * @param bindingView 绑定展示视图
     * @param bindings 绑定集合
     * @param member 成员
     */
    public CommandExecutionContext {
        bindings = List.copyOf(bindings);
    }

    /**
     * 返回组。
     *
     * @return 机器人业务群命令上下文
     */
    public BotGroupCommandContext group() {
        return groupView == null ? null : new BotGroupCommandContext(groupView.entity(), bindingView.entity());
    }

    /** 入站执行需要的启用与身份配对信息，用于同一条消息的渠道关联。 */
    public record Member(Long id, long groupId, String qqId, String memberOpenid, LocalDateTime qqBoundAt,
        boolean enabled) {
        /**
         * 使用给定数据构造成员。
         *
         * @param botGroupMember 机器人业务群成员
         * @return 成员
         */
        public static Member of(BotGroupMember botGroupMember) {
            return botGroupMember == null ? null
                : new Member(botGroupMember.getId(), botGroupMember.getGroupId(), botGroupMember.getQqId(),
                    botGroupMember.getMemberOpenid(), botGroupMember.getQqBoundAt(), botGroupMember.isEnabled());
        }

        /**
         * 提供关联的数据库实体。
         *
         * @return 关联的数据库实体
         */
        public BotGroupMember entity() {
            BotGroupMember value = new BotGroupMember();
            value.setId(id);
            value.setGroupId(groupId);
            value.setQqId(qqId);
            value.setMemberOpenid(memberOpenid);
            value.setQqBoundAt(qqBoundAt);
            value.setEnabled(enabled);
            return value;
        }
    }
}
