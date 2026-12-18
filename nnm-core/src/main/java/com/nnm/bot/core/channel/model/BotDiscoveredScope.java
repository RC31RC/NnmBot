package com.nnm.bot.core.channel.model;

import cn.hutool.core.collection.CollUtil;

import java.util.List;

/**
 * 渠道发现到的群组或其他作用域，不代表数据库中已经存在该作用域。
 *
 * @param scopeType 作用域类型
 * @param scopeKey 平台侧作用域标识
 * @param displayName 作用域显示名称
 * @param memberCount 平台返回的成员数量
 * @param members 平台返回的成员列表
 * @param membersComplete 成员列表是否是平台确认完整的全量结果
 */
public record BotDiscoveredScope(String scopeType, String scopeKey, String displayName, Integer memberCount,
    List<BotDiscoveredMember> members, boolean membersComplete) {


    /**
     * 初始化机器人{@code Discovered}作用域持有的状态与依赖。
     *
     * @param scopeType 作用域类型
     * @param scopeKey 作用域键
     * @param displayName 展示名
     * @param memberCount 成员数量
     * @param members 成员集合
     * @param membersComplete 成员集合完成
     */
    public BotDiscoveredScope {
        members = CollUtil.isEmpty(members) ? List.of() : List.copyOf(members);
    }
}
