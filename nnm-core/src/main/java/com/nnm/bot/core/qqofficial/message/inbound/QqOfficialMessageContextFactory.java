package com.nnm.bot.core.qqofficial.message.inbound;

import cn.hutool.core.text.CharSequenceUtil;
import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.ObjUtil;

import com.nnm.bot.core.qqofficial.message.context.QqOfficialMessageSource;
import com.nnm.bot.core.qqofficial.message.context.QqOfficialMessageAttachmentMapper;
import com.nnm.bot.core.messaging.constant.BotMessageConstants.ReferenceKind;
import com.nnm.bot.core.messaging.constant.BotMessageScope;
import com.nnm.bot.core.messaging.constant.BotMessageConstants.SenderGroupRole;
import com.nnm.bot.core.channel.constant.BotPlatform;
import com.nnm.bot.qqsdk.constant.QqOfficialChatType;
import com.nnm.bot.core.messaging.model.BotIncomingAttachment;
import com.nnm.bot.core.messaging.model.BotMessageContext;
import com.nnm.bot.core.messaging.model.BotMessageReference;
import com.nnm.bot.qqsdk.gateway.dto.QqOfficialGatewayEventDTO;
import com.nnm.bot.qqsdk.gateway.dto.QqOfficialGatewayEventDTO.MentionDTO;
import com.nnm.bot.qqsdk.gateway.dto.QqOfficialGatewayEventDTO.ReferencedMessageDTO;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.regex.Pattern;

import static com.nnm.bot.qqsdk.constant.QqOfficialGatewayEvents.AT_MESSAGE_CREATE;
import static com.nnm.bot.qqsdk.constant.QqOfficialGatewayEvents.C2C_MESSAGE_CREATE;
import static com.nnm.bot.qqsdk.constant.QqOfficialGatewayEvents.DIRECT_MESSAGE_CREATE;
import static com.nnm.bot.qqsdk.constant.QqOfficialGatewayEvents.GROUP_AT_MESSAGE_CREATE;
import static com.nnm.bot.qqsdk.constant.QqOfficialGatewayEvents.GROUP_MESSAGE_CREATE;

/** 将类型化 QQ Gateway 事件转换为平台无关上下文；原始 JSON 用于源协议追踪。 */
public final class QqOfficialMessageContextFactory {
    private static final int REFERENCE_MESSAGE_TYPE = 103;
    private static final Pattern MEMBER_MENTION = Pattern.compile("<@!?[A-Za-z0-9_-]+>");

    /** 此类型通过静态成员使用，无需创建实例。 */
    private QqOfficialMessageContextFactory() {}

    /**
     * 使用给定数据构造QQ 官方消息上下文工厂。
     *
     * @param appId AppID
     * @param eventType 事件类型
     * @param event 事件
     * @param rawJson 原始JSON
     * @return 匹配到的结果，找不到时为空
     */
    public static Optional<BotMessageContext> from(String appId, String eventType, QqOfficialGatewayEventDTO event,
        String rawJson) {
        QqOfficialChatType chatType = chatType(eventType);
        if (chatType == null || event == null || event.author() == null
            || (chatType == QqOfficialChatType.GROUP && Boolean.TRUE.equals(event.author().bot())))
            return Optional.empty();
        String senderId = senderId(chatType, event.author());
        String targetId = switch (chatType) {
            case C2C -> senderId;
            case GROUP -> text(event.groupOpenid());
            case CHANNEL -> text(event.channelId());
            case DIRECT -> text(event.guildId());
        };
        String messageId = text(event.id());
        if (CharSequenceUtil.isBlank(appId) || senderId == null || targetId == null || messageId == null)
            return Optional.empty();
        String content = normalizeContent(ObjUtil.defaultIfNull(event.content(), ""));
        BotMessageScope scope = switch (chatType) {
            case GROUP -> BotMessageScope.GROUP;
            case CHANNEL -> BotMessageScope.CHANNEL;
            case C2C, DIRECT -> BotMessageScope.PRIVATE;
        };
        String displayName = chatType == QqOfficialChatType.GROUP
            ? CharSequenceUtil.firstNonBlank(event.author().memberNickname(), event.author().username()) : null;
        String timestamp = text(event.timestamp());
        return Optional.of(BotMessageContext
            .of(BotPlatform.QQ_OFFICIAL, scope, appId, senderId, targetId, messageId, rawJson, content,
                new QqOfficialMessageSource(eventType, chatType, targetId, messageId, appId, rawJson,
                    createdAt(timestamp), null),
                QqOfficialMessageAttachmentMapper.from(event))
            .withMentionedMemberIds(chatType == QqOfficialChatType.GROUP ? mentions(event) : List.of())
            .withReference(reference(event), index(event, "msg_idx"))
            .withGroupSender(senderRole(chatType, event.author()), displayName));
    }

    /** 以群成员 OpenID 为准。排除唤醒机器人的 @，全体成员不能作为单人操作目标。 */
    private static List<String> mentions(QqOfficialGatewayEventDTO event) {
        if (CharSequenceUtil.contains(event.content(), "<@all>"))
            return List.of("all");
        if (CollUtil.isEmpty(event.mentions()))
            return List.of();
        // 缺少身份的成员仍占一个提及位置，避免指定他人的道具因目标丢失而对自己生效。
        return event.mentions().stream()
            .filter(mention -> mention != null && !Boolean.TRUE.equals(mention.isYou())
                && !Boolean.TRUE.equals(mention.bot()))
            .map(MentionDTO::memberOpenid).map(CharSequenceUtil::nullToEmpty).toList();
    }

    /**
     * 返回发送者标识。
     *
     * @param chatType 会话类型
     * @param author 作者
     * @return 对应的发送者标识
     */
    private static String senderId(QqOfficialChatType chatType, QqOfficialGatewayEventDTO.AuthorDTO author) {
        if (ObjUtil.isNull(author)) {
            return null;
        }
        return switch (chatType) {
            case C2C -> text(author.userOpenid());
            case GROUP -> CharSequenceUtil.firstNonBlank(author.memberOpenid(), author.userOpenid());
            case CHANNEL, DIRECT -> text(author.id());
        };
    }

    /**
     * 返回创建时间。
     *
     * @param timestamp 时间戳
     * @return 匹配或构造出的结果，无法取得时返回 null
     */
    private static Instant createdAt(String timestamp) {
        if (CharSequenceUtil.isBlank(timestamp)) {
            return null;
        }
        return OffsetDateTime.parse(timestamp).toInstant();
    }

    /**
     * 返回发送器角色。
     *
     * @param chatType 会话类型
     * @param author 作者
     * @return 匹配或构造出的结果，无法取得时返回 null
     */
    private static SenderGroupRole senderRole(QqOfficialChatType chatType, QqOfficialGatewayEventDTO.AuthorDTO author) {
        if (chatType != QqOfficialChatType.GROUP || ObjUtil.isNull(author)) {
            return null;
        }
        return SenderGroupRole.fromProtocol(author.memberRole());
    }

    /**
     * 返回引用。
     *
     * @param event 事件
     * @return 匹配或构造出的结果，无法取得时返回 null
     */
    static BotMessageReference reference(QqOfficialGatewayEventDTO event) {
        String id = index(event, "ref_msg_idx");
        ReferencedMessageDTO element = firstElement(event.msgElements());
        if (id == null && Integer.valueOf(REFERENCE_MESSAGE_TYPE).equals(event.messageType()) && element != null)
            id = text(element.msgIdx());
        if (id != null) {
            List<BotIncomingAttachment> referenced =
                element != null && (text(element.msgIdx()) == null || id.equals(text(element.msgIdx())))
                    ? QqOfficialMessageAttachmentMapper.from(element.attachments()) : List.of();
            return new BotMessageReference(ReferenceKind.REFERENCE_INDEX, id, referenced);
        }
        String messageId = referenceMessageId(event);
        if (messageId == null) {
            return null;
        }
        return new BotMessageReference(ReferenceKind.MESSAGE_ID, messageId, List.of());
    }

    /**
     * 返回第一项元素。
     *
     * @param elements {@code elements}
     * @return 匹配或构造出的结果，无法取得时返回 null
     */
    private static ReferencedMessageDTO firstElement(List<ReferencedMessageDTO> elements) {
        if (CollUtil.isEmpty(elements)) {
            return null;
        }
        return elements.getFirst();
    }

    /**
     * 返回引用消息标识。
     *
     * @param event 事件
     * @return 对应的引用消息标识
     */
    private static String referenceMessageId(QqOfficialGatewayEventDTO event) {
        if (ObjUtil.isNull(event.messageReference())) {
            return null;
        }
        return text(event.messageReference().messageId());
    }

    /**
     * 返回索引。
     *
     * @param event 事件
     * @param key 用于检索或存储的键
     * @return 索引文本
     */
    private static String index(QqOfficialGatewayEventDTO event, String key) {
        List<String> ext = event.messageScene() == null ? null : event.messageScene().ext();
        if (ext == null)
            return null;
        for (String entry : ext) {
            if (entry == null)
                continue;
            int separator = entry.indexOf('=');
            if (separator > 0 && key.equals(CharSequenceUtil.trim(entry.substring(0, separator)))) {
                String id = CharSequenceUtil.trim(entry.substring(separator + 1));
                if (CharSequenceUtil.isNotEmpty(id))
                    return id;
            }
        }
        return null;
    }

    /**
     * 提供消息所在的 QQ 会话类型。
     *
     * @param eventType 事件类型
     * @return 消息所在的 QQ 会话类型
     */
    public static QqOfficialChatType chatType(String eventType) {
        return switch (eventType) {
            case C2C_MESSAGE_CREATE -> QqOfficialChatType.C2C;
            case GROUP_AT_MESSAGE_CREATE, GROUP_MESSAGE_CREATE -> QqOfficialChatType.GROUP;
            case AT_MESSAGE_CREATE -> QqOfficialChatType.CHANNEL;
            case DIRECT_MESSAGE_CREATE -> QqOfficialChatType.DIRECT;
            default -> null;
        };
    }

    /**
     * 用指定文字内容构造回复内容。
     *
     * @param value 本次操作接收的值
     * @return 文字内容
     */
    private static String text(String value) {
        return CharSequenceUtil.isBlank(value) ? null : value;
    }

    /**
     * 将 QQ 正文里的成员提及替换成分隔空格，保留原始事件供引用与诊断。
     *
     * @param content 内容
     * @return 供命令匹配和参数解析使用的文本
     */
    private static String normalizeContent(String content) {
        return MEMBER_MENTION.matcher(content).replaceAll(" ").strip();
    }
}
