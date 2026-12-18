package com.nnm.bot.core.qqofficial.message.outbound;

import com.nnm.bot.core.channel.constant.BotChannelCapability;
import com.nnm.bot.core.channel.constant.BotPlatform;
import com.nnm.bot.core.messaging.constant.BotMessageConstants.PartKind;
import com.nnm.bot.core.messaging.model.BotMarkdownMessage;
import com.nnm.bot.core.messaging.model.BotMessagePart;
import com.nnm.bot.core.messaging.model.BotMessageSendPermit;
import com.nnm.bot.core.messaging.model.BotProactiveTarget;
import com.nnm.bot.core.messaging.model.PreparedBotMessage;
import com.nnm.bot.core.messaging.sender.BotProactiveMessageSender;
import com.nnm.bot.core.qqofficial.gateway.QqOfficialGatewayClient;
import com.nnm.bot.core.qqofficial.message.context.QqOfficialMessageSource;
import com.nnm.bot.qqsdk.constant.QqOfficialChatType;
import jakarta.annotation.Resource;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;
import org.springframework.web.util.HtmlUtils;

/** 向已选定的 QQ 官方群目标提交主动消息，由平台校验发送资格。 */
@Component
public class QqOfficialProactiveMessageSender implements BotProactiveMessageSender {
    private static final String MEMBER_MENTION = "<qqbot-at-user id=\"%s\" />";
    private static final Pattern MARKDOWN_PUNCTUATION = Pattern.compile("[\\\\`*_{}\\[\\]()#+.!|~=-]");

    @Resource
    private QqOfficialGatewayClient qqOfficialGatewayClient;

    /**
     * 提供该实现适用的机器人渠道平台。
     *
     * @return 该实现适用的机器人渠道平台
     */
    @Override
    public BotPlatform platform() {
        return BotPlatform.QQ_OFFICIAL;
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
        return QqOfficialMessageSender.supportsCapability(capability, true);
    }

    /**
     * 判断当前实现是否支持组合。
     *
     * @param target 当前操作使用的机器人主动目标
     * @param parts 分片集合
     * @return 当前实现是否支持组合
     */
    @Override
    public boolean supportsComposition(BotProactiveTarget target, List<PartKind> parts) {
        return QqOfficialMessageSender.supportsParts(parts, true);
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
        QqOfficialMessageSource qqOfficialMessageSource =
            new QqOfficialMessageSource("PROACTIVE_GROUP_MESSAGE", QqOfficialChatType.GROUP,
                botProactiveTarget.conversationId(), null, botProactiveTarget.botAccountId(), null, null, null);
        boolean mentionsRequired = !botProactiveTarget.mentionUserIds().isEmpty();
        // 键盘独立于正文，组装群成员提及时保留原有按钮。
        BotMessagePart.Keyboard keyboard =
            !parts.isEmpty() && parts.getLast() instanceof BotMessagePart.Keyboard last ? last : null;
        if (keyboard != null)
            parts = parts.subList(0, parts.size() - 1);
        if (mentionsRequired && parts.size() == 1 && parts.getFirst() instanceof BotMessagePart.Image image) {
            parts = List.of(mentionedMarkdown(botProactiveTarget, ""), image);
        } else if (mentionsRequired && !parts.isEmpty() && parts.getFirst() instanceof BotMessagePart.Text text
            && (parts.size() == 1 || parts.size() == 2 && parts.get(1) instanceof BotMessagePart.Image)) {
            BotMessagePart.Markdown mentionedText = mentionedMarkdown(botProactiveTarget, text.content());
            parts = parts.size() == 1 ? List.of(mentionedText) : List.of(mentionedText, parts.get(1));
        }
        boolean mentionedImage = mentionsRequired && parts.size() == 2;
        if (keyboard != null) {
            parts = new ArrayList<>(parts);
            parts.add(keyboard);
        }
        if (mentionedImage)
            return qqOfficialGatewayClient.apiClient(botProactiveTarget.botAccountId()).prepare(qqOfficialMessageSource,
                parts, BotMessageSendPermit.unrestricted(), false);
        return qqOfficialGatewayClient.apiClient(botProactiveTarget.botAccountId()).prepare(qqOfficialMessageSource,
            parts, BotMessageSendPermit.unrestricted());
    }

    /**
     * 将群成员提及放进渠道 Markdown，可随单张通知图片一起发送。
     *
     * @param target 群组及被提及成员
     * @param text 可选正文
     * @return 保留原正文的提及内容
     */
    private BotMessagePart.Markdown mentionedMarkdown(BotProactiveTarget target, String text) {
        // QQ 群对指定成员的提醒只在 Markdown 中解析。
        String mentions = target.mentionUserIds().stream()
            .map(openid -> MEMBER_MENTION.formatted(HtmlUtils.htmlEscape(openid))).collect(Collectors.joining(" "));
        String body = MARKDOWN_PUNCTUATION.matcher(HtmlUtils.htmlEscape(text)).replaceAll("\\\\$0");
        String markdown =
            body.isEmpty() ? mentions : mentions + "\n\n" + body.lines().collect(Collectors.joining("  \n"));
        return new BotMessagePart.Markdown(BotMarkdownMessage.content(markdown), text);
    }
}
