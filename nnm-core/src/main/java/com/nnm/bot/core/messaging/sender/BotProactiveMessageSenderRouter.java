package com.nnm.bot.core.messaging.sender;

import com.nnm.bot.core.messaging.constant.BotMessageConstants.PartKind;
import com.nnm.bot.common.error.BusinessException;
import com.nnm.bot.core.channel.constant.BotChannelErrorCode;
import com.nnm.bot.core.channel.constant.BotPlatform;
import com.nnm.bot.core.messaging.model.BotProactiveGroupMessage;
import com.nnm.bot.core.messaging.model.BotProactiveTarget;
import com.nnm.bot.core.messaging.model.BotMessagePart;
import com.nnm.bot.core.messaging.model.PreparedBotMessage;
import com.nnm.bot.core.channel.constant.BotChannelCapability;
import com.nnm.bot.core.plugin.response.ReplyTarget;
import org.springframework.stereotype.Component;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/** 按平台路由主动消息发送器。 */
@Component
public class BotProactiveMessageSenderRouter {

    private final Map<BotPlatform, BotProactiveMessageSender> senders;

    /**
     * 初始化机器人主动消息发送器路由器持有的状态与依赖。
     *
     * @param senders {@code senders}
     */
    public BotProactiveMessageSenderRouter(List<BotProactiveMessageSender> senders) {
        EnumMap<BotPlatform, BotProactiveMessageSender> indexed = new EnumMap<>(BotPlatform.class);
        for (BotProactiveMessageSender botProactiveMessageSender : senders) {
            BotProactiveMessageSender previous =
                indexed.put(botProactiveMessageSender.platform(), botProactiveMessageSender);
            if (previous != null) {
                throw new IllegalStateException(
                    "Duplicate proactive message sender: " + botProactiveMessageSender.platform());
            }
        }
        this.senders = Map.copyOf(indexed);
    }

    /**
     * 发送组文本。
     *
     * @param platform 平台
     * @param message 消息
     */
    public void sendGroupText(BotPlatform platform, BotProactiveGroupMessage message) {
        BotProactiveTarget botProactiveTarget = new BotProactiveTarget(platform, message.botAccountId(),
            message.conversationId(), message.mentionUserIds());
        try (PreparedBotMessage prepared =
            prepare(botProactiveTarget, List.of(new BotMessagePart.Text(message.text())))) {
            prepared.send();
        }
    }

    /**
     * 返回目标。
     *
     * @param target 当前操作使用的机器人主动目标
     * @return 匹配或构造出的结果，无法取得时返回 null
     */
    public ReplyTarget target(BotProactiveTarget target) {
        BotProactiveMessageSender sender = sender(target.platform());
        return new ReplyTarget() {
            /**
             * 判断当前实现是否支持指定能力。
             *
             * @param capability 能力
             * @return 当前实现是否支持指定能力
             */
            @Override
            public boolean supports(BotChannelCapability capability) {
                return sender.supports(target, capability);
            }

            /**
             * 判断当前实现是否支持组合。
             *
             * @param kinds 类型集合
             * @return 当前实现是否支持组合
             */
            @Override
            public boolean supportsComposition(List<PartKind> kinds) {
                return sender.supportsComposition(target, kinds);
            }

            /**
             * 判断当前条件是否允许预留。
             *
             * @param messages 消息
             * @return 当前条件是否允许预留
             */
            @Override
            public boolean canReserve(int messages) {
                return messages > 0;
            }

            /**
             * 返回提及后台用户标识。
             *
             * @return 对应的提及后台用户标识
             */
            @Override
            public String mentionUserId() {
                return null;
            }
        };
    }

    /**
     * 准备预处理完成的机器人消息。
     *
     * @param target 当前操作使用的机器人主动目标
     * @param parts 分片集合
     * @return 预处理完成的机器人消息
     */
    public PreparedBotMessage prepare(BotProactiveTarget target, List<BotMessagePart> parts) {
        return sender(target.platform()).prepare(target, parts);
    }

    /**
     * 按渠道平台选择主动消息发送器。
     *
     * @param platform 平台
     * @return 机器人主动消息发送器
     */
    private BotProactiveMessageSender sender(BotPlatform platform) {
        BotProactiveMessageSender sender = senders.get(platform);
        if (sender == null) {
            throw new BusinessException(BotChannelErrorCode.CHANNEL_NOT_REGISTERED);
        }
        return sender;
    }
}
