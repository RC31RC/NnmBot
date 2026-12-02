package com.nnm.bot.core.plugin.response.receipt;

import com.nnm.bot.core.channel.constant.BotPlatform;

/**
 * 一次回复或通知在实际出站渠道上的关联信息。
 *
 * @param platform 实际发送渠道
 * @param conversationId 出站群组或会话
 * @param correlationId 命令 trace ID 或通知提交 ID
 * @param commandCode 命令编码，系统提示或主动通知可为空
 */
public record DeliveryReceiptContextDTO(BotPlatform platform, String conversationId, String correlationId,
    String commandCode) {
}
