package com.nnm.bot.core.messaging.sender;

import com.nnm.bot.common.error.BusinessException;
import com.nnm.bot.core.channel.constant.BotChannelCapability;
import com.nnm.bot.core.channel.constant.BotChannelErrorCode;
import com.nnm.bot.core.channel.constant.BotPlatform;
import com.nnm.bot.core.messaging.constant.BotMessageConstants.PartKind;
import com.nnm.bot.core.messaging.constant.BotMessageConstants;
import com.nnm.bot.core.messaging.exception.BotMessageDiagnostics;
import com.nnm.bot.core.messaging.model.BotMessagePart;
import com.nnm.bot.core.messaging.model.BotProactiveGroupMessage;
import com.nnm.bot.core.messaging.model.BotProactiveTarget;
import com.nnm.bot.core.messaging.model.PreparedBotMessage;
import com.nnm.bot.core.messaging.model.RelatedCommand;
import com.nnm.bot.core.plugin.response.CommandRelatedActionProvider;
import com.nnm.bot.core.plugin.response.ReplyPlanner;
import com.nnm.bot.core.plugin.response.ReplyTarget;
import jakarta.annotation.Resource;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Supplier;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;

/** 按平台路由主动消息发送器。 */
@Slf4j
@Component
public class BotProactiveMessageSenderRouter {

    private final Map<BotPlatform, BotProactiveMessageSender> senders;
    /** 插件注册完成后才读取导航解析器，避免主动发送器与命令注册表相互初始化。 */
    @Resource
    private ObjectProvider<CommandRelatedActionProvider> commandRelatedActionProviderLookup;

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
            message.conversationId(), message.mentionUserIds(), false);
        try (PreparedBotMessage prepared =
            prepare(botProactiveTarget, List.of(new BotMessagePart.Text(message.text())))) {
            prepared.send();
        }
    }

    /** 每项的一组操作必须随对应收件人整组投递。无键盘渠道沿用正文容量。 */
    public int cardBatchSize(BotProactiveTarget target, int actionsPerItem, int contentLimit) {
        if (actionsPerItem < 1 || contentLimit < 1)
            throw new IllegalArgumentException("卡片操作数和正文容量必须为正数");
        if (!target(target).supports(BotChannelCapability.NATIVE_KEYBOARD))
            return contentLimit;
        return Math.min(contentLimit, Math.max(1, BotMessageConstants.MAX_KEYBOARD_ROWS / actionsPerItem));
    }

    /** 仅在支持原生操作时才读取触发词。可选导航异常不能中断已经认领的任务提醒。 */
    private BotMessagePart.Keyboard cardKeyboard(Supplier<List<RelatedCommand>> navigation) {
        try {
            CommandRelatedActionProvider provider = commandRelatedActionProviderLookup.getObject();
            return ReplyPlanner.cardKeyboard(provider.actions(null, navigation.get())).orElse(null);
        } catch (RuntimeException failure) {
            log.warn("主动卡片导航解析失败，保留正文 原因={}", BotMessageDiagnostics.reason(failure));
            return null;
        }
    }

    /**
     * 以同一份卡片内容按实际渠道能力准备消息。各分支按需取值，纯文字渠道不启动渲染。 仅在发送前允许图片降级，发送异常由上层根据回执决定是否切换目标。
     */
    public void sendCard(BotProactiveTarget target, Supplier<Optional<BotMessagePart.Image>> imageSupplier,
        Supplier<String> textSupplier, Supplier<List<RelatedCommand>> navigation) {
        ReplyTarget capabilities = target(target);
        BotMessagePart.Keyboard keyboard =
            capabilities.supports(BotChannelCapability.NATIVE_KEYBOARD) ? cardKeyboard(navigation) : null;
        PreparedBotMessage prepared = null;
        if (capabilities.supportsComposition(List.of(PartKind.IMAGE))) {
            try {
                Optional<BotMessagePart.Image> image = imageSupplier.get();
                if (image.isPresent()) {
                    boolean withKeyboard = keyboard != null
                        && capabilities.supportsComposition(List.of(PartKind.IMAGE, PartKind.KEYBOARD));
                    prepared = prepare(target, withKeyboard ? List.of(image.get(), keyboard) : List.of(image.get()));
                }
            } catch (RuntimeException failure) {
                log.warn("主动卡片图片准备失败，使用文字 渠道={} 原因={}", target.platform(), BotMessageDiagnostics.reason(failure),
                    failure);
            }
        }
        if (prepared == null) {
            String text = textSupplier.get();
            if (keyboard == null || !capabilities.supportsComposition(List.of(PartKind.TEXT, PartKind.KEYBOARD))) {
                sendGroupText(target.platform(), new BotProactiveGroupMessage(target.botAccountId(),
                    target.conversationId(), text, target.mentionUserIds()));
                return;
            }
            prepared = prepare(target, List.of(new BotMessagePart.Text(text), keyboard));
        }
        try (PreparedBotMessage message = prepared) {
            message.send();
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
