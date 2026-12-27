package com.nnm.bot.core.onebot.message.outbound;

import com.nnm.bot.core.group.cache.GroupMessageEchoGuard;
import com.nnm.bot.core.messaging.model.BotMessagePart.Image;
import com.nnm.bot.core.messaging.constant.BotMessageConstants.PartKind;
import com.nnm.bot.core.messaging.model.BotMessagePart.Text;
import com.mikuac.shiro.common.utils.MsgUtils;
import com.mikuac.shiro.core.Bot;
import com.mikuac.shiro.core.BotContainer;
import com.nnm.bot.common.error.BusinessException;
import com.nnm.bot.core.config.ReplyProperties;
import com.nnm.bot.core.channel.constant.BotChannelCapability;
import com.nnm.bot.core.onebot.constant.OneBotErrorCode;
import com.nnm.bot.core.channel.constant.BotPlatform;
import com.nnm.bot.core.messaging.exception.BotMessageNotSentException;
import com.nnm.bot.core.messaging.model.BotMessagePart;
import com.nnm.bot.core.messaging.model.BotMessageSendPermit;
import com.nnm.bot.core.messaging.model.BotProactiveTarget;
import com.nnm.bot.core.messaging.model.PreparedBotMessage;
import com.nnm.bot.core.messaging.sender.BotProactiveMessageSender;
import jakarta.annotation.Resource;
import java.io.IOException;
import java.util.List;
import org.springframework.stereotype.Component;

/** 主动群消息直接调用群发送接口，保持图文顺序且不伪造入站事件。 */
@Component
public class OneBotProactiveMessageSender implements BotProactiveMessageSender {
    /** 在提交群消息时登记文本摘要，供官方渠道识别回声。 */
    @Resource
    private GroupMessageEchoGuard groupMessageEchoGuard;

    @Resource
    private BotContainer botContainer;
    @Resource
    private ReplyProperties replyProperties;

    /**
     * 提供该实现适用的机器人渠道平台。
     *
     * @return 该实现适用的机器人渠道平台
     */
    @Override
    public BotPlatform platform() {
        return BotPlatform.ONEBOT;
    }

    /**
     * 判断当前实现是否支持指定能力。
     *
     * @param target 当前操作使用的机器人主动目标
     * @param capability 能力
     * @return 当前实现是否支持指定能力
     */
    @Override
    public boolean supports(BotProactiveTarget target, BotChannelCapability capability) {
        return capability == BotChannelCapability.TEXT_MESSAGE || capability == BotChannelCapability.IMAGE_MESSAGE
            || capability == BotChannelCapability.GROUP_MENTION_ALL;
    }

    /**
     * 判断当前实现是否支持组合。
     *
     * @param target 当前操作使用的机器人主动目标
     * @param kinds 类型集合
     * @return 当前实现是否支持组合
     */
    @Override
    public boolean supportsComposition(BotProactiveTarget target, List<PartKind> kinds) {
        return !kinds.isEmpty() && kinds.stream().allMatch(kind -> kind == PartKind.TEXT || kind == PartKind.IMAGE);
    }

    /**
     * 准备预处理完成的机器人消息。
     *
     * @param botProactiveTarget 机器人主动目标
     * @param parts 分片集合
     * @return 预处理完成的机器人消息
     */
    @Override
    public PreparedBotMessage prepare(BotProactiveTarget botProactiveTarget, List<BotMessagePart> parts) {
        Bot bot = botContainer.robots.get(parseId(botProactiveTarget.botAccountId()));
        if (bot == null)
            throw new BotMessageNotSentException("OneBot 机器人当前未连接");
        long group = parseId(botProactiveTarget.conversationId());
        if (parts.isEmpty() || parts.stream()
            .anyMatch(part -> !(part instanceof BotMessagePart.Text) && !(part instanceof BotMessagePart.Image))) {
            throw new BotMessageNotSentException("OneBot 主动消息不支持当前内容组合");
        }
        MsgUtils builder = MsgUtils.builder();
        // 提醒由通知选项单独生成，正文仍按普通文本转义，不能借手写 CQ 码触发。
        if (botProactiveTarget.mentionAll()) {
            builder.atAll().text(" ");
        } else {
            botProactiveTarget.mentionUserIds().forEach(user -> builder.at(parseId(user)));
        }
        StringBuilder plainText = new StringBuilder();
        for (BotMessagePart part : parts) {
            switch (part) {
                case Text text -> {
                    builder.text(OneBotMessageSender.escapeText(text.content()));
                    plainText.append(text.content());
                }
                case Image image -> {
                    try {
                        builder.img(image.resource().readAllBytes(replyProperties.getMaxImageBytes()));
                    } catch (IOException exception) {
                        throw new BusinessException(OneBotErrorCode.PROACTIVE_IMAGE_READ_FAILED, exception);
                    }
                }
                default -> throw new BotMessageNotSentException("Unsupported proactive content");
            }
        }
        String message = builder.build();
        return new PreparedBotMessage(() -> {
            groupMessageEchoGuard.recordOneBotSend(botProactiveTarget.botAccountId(),
                botProactiveTarget.conversationId(), plainText.toString());
            return OneBotMessageSender.receipt(bot.sendGroupMsg(group, message, false));
        }, () -> {
        }, BotMessageSendPermit.unrestricted());
    }

    /**
     * 解析标识。
     *
     * @param value 本次操作接收的值
     * @return 解析标识
     */
    private long parseId(String value) {
        try {
            return Long.parseLong(value);
        } catch (NumberFormatException exception) {
            throw new BotMessageNotSentException("OneBot 账号、群组和提醒对象必须是有效数字", exception);
        }
    }
}
