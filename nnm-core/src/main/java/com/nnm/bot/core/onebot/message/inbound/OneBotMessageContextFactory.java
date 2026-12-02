package com.nnm.bot.core.onebot.message.inbound;

import cn.hutool.core.text.CharSequenceUtil;

import com.nnm.bot.core.onebot.message.context.OneBotMessageSource;
import com.nnm.bot.core.onebot.message.context.OneBotMessageAttachmentMapper;
import com.nnm.bot.core.messaging.model.BotIncomingAttachment;
import cn.hutool.core.util.ObjUtil;
import com.mikuac.shiro.core.Bot;
import com.mikuac.shiro.dto.event.message.AnyMessageEvent;
import com.nnm.bot.core.messaging.model.BotMessageContext;
import com.nnm.bot.core.messaging.model.BotMessageReference;
import com.nnm.bot.core.messaging.constant.BotMessageConstants.ReferenceKind;
import com.nnm.bot.core.messaging.constant.BotMessageScope;
import com.nnm.bot.core.messaging.constant.BotMessageConstants.SenderGroupRole;
import com.nnm.bot.core.channel.constant.BotPlatform;
import java.util.stream.Collectors;

import java.util.List;
import java.util.Objects;

/**
 * 将 OneBot SDK 事件复制为稳定的核心消息模型。
 *
 * <p>
 * 命令层只依赖 {@link BotMessageContext}；原始 SDK 对象仅保存在 native source 中， 供最终发送响应时定位机器人实例和原消息。
 * </p>
 */
public final class OneBotMessageContextFactory {

    private OneBotMessageContextFactory() {}

    /**
     * 归一化会话标识、纯文本和附件，不执行命令匹配或外部 I/O。
     */
    public static BotMessageContext from(Bot bot, AnyMessageEvent event) {
        Objects.requireNonNull(bot, "bot must not be null");
        Objects.requireNonNull(event, "event must not be null");

        BotMessageScope scope = switch (event.getMessageType()) {
            case "group" -> BotMessageScope.GROUP;
            case "guild" -> BotMessageScope.CHANNEL;
            default -> BotMessageScope.PRIVATE;
        };
        String accountId = String.valueOf(bot.getSelfId());
        String senderId = senderId(scope, event);
        String conversationId = conversationId(scope, event, senderId);
        String rawMessage = Objects.requireNonNullElse(event.getRawMessage(), "");
        String message = event.getPlainText();
        if (message == null && event.getArrayMsg() != null) {
            message = event.getArrayMsg().stream().filter(segment -> "text".equalsIgnoreCase(segment.getRawType()))
                .map(segment -> Objects.requireNonNullElse(segment.getStringData("text"), ""))
                .collect(Collectors.joining());
        }

        return BotMessageContext
            .of(BotPlatform.ONEBOT, scope, accountId, senderId, conversationId, messageId(event), rawMessage, message,
                new OneBotMessageSource(bot, replyEvent(event)), attachments(event))
            .withReference(reference(event), null).withSenderGroupRole(groupRole(scope, event));
    }

    private static String senderId(BotMessageScope scope, AnyMessageEvent event) {
        if (scope == BotMessageScope.GROUP && ObjUtil.isNotNull(event.getAnonymous())) {
            return "anonymous:" + event.getAnonymous().getId();
        }
        return String.valueOf(Objects.requireNonNullElse(event.getUserId(), 0L));
    }

    private static String conversationId(BotMessageScope scope, AnyMessageEvent event, String senderId) {
        if (scope != BotMessageScope.GROUP) {
            return senderId;
        }
        return String.valueOf(Objects.requireNonNullElse(event.getGroupId(), 0L));
    }

    private static String messageId(AnyMessageEvent event) {
        if (ObjUtil.isNull(event.getMessageId())) {
            return null;
        }
        return String.valueOf(event.getMessageId());
    }

    private static SenderGroupRole groupRole(BotMessageScope scope, AnyMessageEvent event) {
        if (scope != BotMessageScope.GROUP) {
            return null;
        }
        return senderRole(event);
    }

    private static SenderGroupRole senderRole(AnyMessageEvent event) {
        if (event.getSender() == null || event.getAnonymous() != null) {
            return null;
        }
        return SenderGroupRole.fromProtocol(event.getSender().getRole());
    }

    /** 只解析当前消息的 reply 段，不在渠道回调中查询原消息。 */
    private static BotMessageReference reference(AnyMessageEvent event) {
        if (event.getArrayMsg() == null)
            return null;
        return event.getArrayMsg().stream().filter(segment -> "reply".equalsIgnoreCase(segment.getRawType()))
            .map(segment -> segment.getStringData("id")).filter(id -> id != null && !CharSequenceUtil.isBlank(id))
            .findFirst().map(id -> new BotMessageReference(ReferenceKind.MESSAGE_ID, id, List.of())).orElse(null);
    }

    private static AnyMessageEvent replyEvent(AnyMessageEvent source) {
        // 发送只需要定位字段；排队不能额外持有完整消息段、Base64 或 SDK sender 对象。
        AnyMessageEvent reply = new AnyMessageEvent();
        reply.setMessageType(source.getMessageType());
        reply.setUserId(source.getUserId());
        reply.setGroupId(source.getGroupId());
        reply.setMessageId(source.getMessageId());
        return reply;
    }

    private static List<BotIncomingAttachment> attachments(AnyMessageEvent event) {
        return OneBotMessageAttachmentMapper.from(event.getArrayMsg());
    }
}
