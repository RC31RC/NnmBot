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

    /** 此类型通过静态成员使用，无需创建实例。 */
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

        // 只复制展示名。队列中不保留 SDK 的 sender 对象，匿名消息也不采集真实名称。
        String displayName = scope == BotMessageScope.GROUP && event.getAnonymous() == null && event.getSender() != null
            ? CharSequenceUtil.firstNonBlank(event.getSender().getCard(), event.getSender().getNickname()) : null;
        return BotMessageContext
            .of(BotPlatform.ONEBOT, scope, accountId, senderId, conversationId, messageId(event), rawMessage, message,
                new OneBotMessageSource(bot, replyEvent(event)), attachments(event))
            .withMentionedMemberIds(mentions(event, accountId)).withReference(reference(event), null)
            .withGroupSender(groupRole(scope, event), displayName);
    }

    /** 仅解析 SDK 的 at 段，不从普通文本推断昵称或账号。 */
    private static List<String> mentions(AnyMessageEvent event, String accountId) {
        if (event.getArrayMsg() == null || event.getArrayMsg().isEmpty())
            return List.of();
        return event.getArrayMsg().stream().filter(segment -> "at".equalsIgnoreCase(segment.getRawType()))
            .map(segment -> segment.getStringData("qq")).filter(id -> !accountId.equals(id))
            .map(CharSequenceUtil::nullToEmpty).toList();
    }

    /**
     * 返回发送者标识。
     *
     * @param scope 作用域
     * @param event 事件
     * @return 对应的发送者标识
     */
    private static String senderId(BotMessageScope scope, AnyMessageEvent event) {
        if (scope == BotMessageScope.GROUP && ObjUtil.isNotNull(event.getAnonymous())) {
            return "anonymous:" + event.getAnonymous().getId();
        }
        return String.valueOf(Objects.requireNonNullElse(event.getUserId(), 0L));
    }

    /**
     * 返回会话标识。
     *
     * @param scope 作用域
     * @param event 事件
     * @param senderId 发送者标识
     * @return 对应的会话标识
     */
    private static String conversationId(BotMessageScope scope, AnyMessageEvent event, String senderId) {
        if (scope != BotMessageScope.GROUP) {
            return senderId;
        }
        return String.valueOf(Objects.requireNonNullElse(event.getGroupId(), 0L));
    }

    /**
     * 返回消息标识。
     *
     * @param event 事件
     * @return 对应的消息标识
     */
    private static String messageId(AnyMessageEvent event) {
        if (ObjUtil.isNull(event.getMessageId())) {
            return null;
        }
        return String.valueOf(event.getMessageId());
    }

    /**
     * 返回群内角色。
     *
     * @param scope 作用域
     * @param event 事件
     * @return 匹配或构造出的结果，无法取得时返回 null
     */
    private static SenderGroupRole groupRole(BotMessageScope scope, AnyMessageEvent event) {
        if (scope != BotMessageScope.GROUP) {
            return null;
        }
        return senderRole(event);
    }

    /**
     * 返回发送器角色。
     *
     * @param event 事件
     * @return 匹配或构造出的结果，无法取得时返回 null
     */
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

    /**
     * 返回回复事件。
     *
     * @param anyMessageEvent {@code any}消息事件
     * @return {@code Any}消息事件
     */
    private static AnyMessageEvent replyEvent(AnyMessageEvent anyMessageEvent) {
        // 发送只需要定位字段；排队不能额外持有完整消息段、Base64 或 SDK sender 对象。
        AnyMessageEvent reply = new AnyMessageEvent();
        reply.setMessageType(anyMessageEvent.getMessageType());
        reply.setUserId(anyMessageEvent.getUserId());
        reply.setGroupId(anyMessageEvent.getGroupId());
        reply.setMessageId(anyMessageEvent.getMessageId());
        return reply;
    }

    /**
     * 返回符合当前条件的附件集合。
     *
     * @param event 事件
     * @return 匹配到的机器人入站附件列表
     */
    private static List<BotIncomingAttachment> attachments(AnyMessageEvent event) {
        return OneBotMessageAttachmentMapper.from(event.getArrayMsg());
    }
}
