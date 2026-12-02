package com.nnm.bot.qqsdk.config;

import java.time.Duration;
import java.util.Objects;

/**
 * 单个 Gateway 会话的连接和订阅配置。
 *
 * @param connectTimeout 握手与等待 READY 时分别允许的最长时间
 * @param reconnectDelay 重连间隔
 * @param intents QQ 事件订阅掩码
 * @param shardIndex 当前分片序号，从 0 开始
 * @param shardCount 分片总数
 * @param maxPayloadChars 一个 Gateway 完整文本载荷允许的最大 UTF-16 字符数
 */
public record QqOfficialGatewayOptions(Duration connectTimeout, Duration reconnectDelay, long intents, int shardIndex,
    int shardCount, int maxPayloadChars) {
    public QqOfficialGatewayOptions {
        Objects.requireNonNull(connectTimeout);
        Objects.requireNonNull(reconnectDelay);
        if (intents < 0 || shardIndex < 0 || shardCount <= shardIndex || connectTimeout.isNegative()
            || connectTimeout.isZero() || reconnectDelay.isNegative() || maxPayloadChars < 1) {
            throw new IllegalArgumentException("无效的 QQ Gateway 订阅、分片、超时或载荷上限");
        }
    }
}
