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
 * @param messageId 平台消息标识；按钮回调中为用于确认点击的互动载荷 ID
 * @param appId 当前机器人应用 ID
 * @param rawEvent 平台返回的原始事件 JSON
 * @param messageCreatedAt 平台消息创建时间；主动发送或协议未提供时为空
 * @param eventId 可用于被动回复的 Gateway 外层事件 ID；普通消息为空
 */
public record QqOfficialMessageSource(String eventType, QqOfficialChatType chatType, String targetId, String messageId,
    String appId, String rawEvent, Instant messageCreatedAt, String eventId) implements BotInboundSource {

    /**
     * 检查渠道仅是否满足条件。
     *
     * @return 检查通过时返回 true
     */
    @Override
    public boolean channelOnly() {
        return QqOfficialGatewayEventType.INTERACTION_CREATE.name().equals(eventType);
    }

    /**
     * 判断当前实现是否支持媒体。
     *
     * @return 当前实现是否支持媒体
     */
    public boolean supportsMedia() {
        return chatType.supportsMedia();
    }

    /**
     * 判断当前策略是否需要消息类型。
     *
     * @return 当前策略是否需要消息类型
     */
    public boolean requiresMessageType() {
        return chatType.supportsMedia();
    }
}
