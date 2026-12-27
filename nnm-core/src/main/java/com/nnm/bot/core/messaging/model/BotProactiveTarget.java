package com.nnm.bot.core.messaging.model;

import cn.hutool.core.text.CharSequenceUtil;

import com.nnm.bot.core.channel.constant.BotChannelCapability;
import com.nnm.bot.core.channel.constant.BotPlatform;
import java.util.List;
import java.util.Objects;

/** 主动群目标带账号作用域；QQ OpenID 不能跨应用当作同一群。 */
public record BotProactiveTarget(BotPlatform platform, String botAccountId, String conversationId,
    List<String> mentionUserIds, boolean mentionAll) {
    /**
     * 初始化机器人主动目标持有的状态与依赖。
     *
     * @param platform 平台
     * @param botAccountId 机器人账号标识
     * @param conversationId 会话标识
     * @param mentionUserIds 提及用户标识集合
     * @param mentionAll 原生全体提醒，与指定成员互斥
     */
    public BotProactiveTarget {
        Objects.requireNonNull(platform, "platform");
        if (botAccountId == null || CharSequenceUtil.isBlank(botAccountId) || conversationId == null
            || CharSequenceUtil.isBlank(conversationId)) {
            throw new IllegalArgumentException("Proactive account and conversation are required");
        }
        mentionUserIds = List.copyOf(mentionUserIds);
        if (mentionAll && (!mentionUserIds.isEmpty()
            || !platform.capabilities().contains(BotChannelCapability.GROUP_MENTION_ALL))) {
            throw new IllegalArgumentException("全体提醒要求渠道支持，且不能同时指定成员");
        }
    }

    /**
     * 提供用于识别同一对象的业务身份。
     *
     * @return 用于识别同一对象的业务身份
     */
    public String identity() {
        return platform + ":GROUP:" + (platform == BotPlatform.QQ_OFFICIAL ? botAccountId + ":" : "") + conversationId;
    }
}
