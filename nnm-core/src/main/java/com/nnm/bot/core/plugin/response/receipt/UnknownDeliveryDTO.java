package com.nnm.bot.core.plugin.response.receipt;

import com.nnm.bot.core.channel.constant.BotPlatform;

/**
 * 一次平台发送无法确认结果时的诊断上下文。
 *
 * @param platform 实际执行发送的渠道
 * @param botAccountId 出站机器人账号
 * @param conversationId 出站群组或会话标识
 * @param correlationId 命令 trace ID 或主动通知提交 ID
 * @param commandCode 命令稳定编码；主动通知和系统提示没有命令编码
 * @param logicalMessage 原逻辑消息序号，从零开始
 * @param part 渠道消息分片序号，从零开始
 * @param cause 无法确认发送结果的原始异常
 */
public record UnknownDeliveryDTO(BotPlatform platform, String botAccountId, String conversationId, String correlationId,
    String commandCode, int logicalMessage, int part, RuntimeException cause) {
}
