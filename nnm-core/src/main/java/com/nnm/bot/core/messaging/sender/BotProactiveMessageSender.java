package com.nnm.bot.core.messaging.sender;

import com.nnm.bot.core.messaging.constant.BotMessageConstants.PartKind;
import com.nnm.bot.core.channel.constant.BotChannelCapability;
import com.nnm.bot.core.channel.constant.BotPlatform;
import com.nnm.bot.core.messaging.model.BotMessagePart;
import com.nnm.bot.core.messaging.model.BotProactiveTarget;
import com.nnm.bot.core.messaging.model.PreparedBotMessage;
import java.util.List;

/** 主动消息使用独立目标，不借用入站回执或被动回复额度。 */
public interface BotProactiveMessageSender {
    /**
     * 提供该实现适用的机器人渠道平台。
     *
     * @return 该实现适用的机器人渠道平台
     */
    BotPlatform platform();

    /**
     * 判断当前实现是否支持指定能力。
     *
     * @param target 当前操作使用的机器人主动目标
     * @param capability 能力
     * @return 当前实现是否支持指定能力
     */
    boolean supports(BotProactiveTarget target, BotChannelCapability capability);

    /**
     * 判断当前实现是否支持组合。
     *
     * @param target 当前操作使用的机器人主动目标
     * @param kinds 类型集合
     * @return 当前实现是否支持组合
     */
    boolean supportsComposition(BotProactiveTarget target, List<PartKind> kinds);

    /**
     * 准备预处理完成的机器人消息。
     *
     * @param target 当前操作使用的机器人主动目标
     * @param parts 分片集合
     * @return 预处理完成的机器人消息
     */
    PreparedBotMessage prepare(BotProactiveTarget target, List<BotMessagePart> parts);
}
