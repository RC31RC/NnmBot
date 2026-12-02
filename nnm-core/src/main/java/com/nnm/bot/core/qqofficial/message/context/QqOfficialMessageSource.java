package com.nnm.bot.core.qqofficial.message.context;

import com.nnm.bot.qqsdk.constant.QqOfficialChatType;
import com.nnm.bot.qqsdk.constant.QqOfficialGatewayEventType;
import com.nnm.bot.core.messaging.model.BotInboundSource;
import java.time.Instant;

/**
 * QQ 官方机器人消息来源的协议适配结果。
 *
 * @param eventType QQ 官方事件类型
 * @param chatType 会话类型
 * @param targetId 会话或群组标识
 * @param messageId 平台消息标识
 * @param appId 当前机器人应用 ID
 * @param rawEvent 平台返回的原始事件 JSON
 * @param messageCreatedAt 平台消息创建时间；主动发送或协议未提供时为空
 */
public record QqOfficialMessageSource(String eventType, QqOfficialChatType chatType, String targetId, String messageId,
    String appId, String rawEvent, Instant messageCreatedAt) implements BotInboundSource {

    @Override
    public boolean channelOnly() {
        return QqOfficialGatewayEventType.INTERACTION_CREATE.name().equals(eventType);
    }

    public boolean supportsMedia() {
        return chatType.supportsMedia();
    }

    public boolean requiresMessageType() {
        return chatType.supportsMedia();
    }
}
