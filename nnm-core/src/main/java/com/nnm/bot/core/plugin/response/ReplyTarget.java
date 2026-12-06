package com.nnm.bot.core.plugin.response;

import com.nnm.bot.core.channel.constant.BotChannelCapability;
import com.nnm.bot.core.messaging.constant.BotMessageConstants.PartKind;
import java.util.List;

/** 规划仅使用目标能力与预算；主动目标无需构造入站消息或借用回复回执。 */
public interface ReplyTarget {
    /**
     * 判断当前实现是否支持指定能力。
     *
     * @param capability 能力
     * @return 当前实现是否支持指定能力
     */
    boolean supports(BotChannelCapability capability);

    /**
     * 判断当前实现是否支持组合。
     *
     * @param kinds 类型集合
     * @return 当前实现是否支持组合
     */
    boolean supportsComposition(List<PartKind> kinds);

    /**
     * 判断当前条件是否允许预留。
     *
     * @param messages 消息
     * @return 当前条件是否允许预留
     */
    boolean canReserve(int messages);

    /**
     * 返回提及后台用户标识。
     *
     * @return 对应的提及后台用户标识
     */
    String mentionUserId();
}
