package com.nnm.bot.core.channel.model;

import cn.hutool.core.collection.CollUtil;
import java.util.List;

/** 已知平台作用域的成员查询结果。 */
public record BotMemberQueryResult(List<BotDiscoveredMember> members, boolean complete) {

    public BotMemberQueryResult {
        members = CollUtil.isEmpty(members) ? List.of() : List.copyOf(members);
    }
}
