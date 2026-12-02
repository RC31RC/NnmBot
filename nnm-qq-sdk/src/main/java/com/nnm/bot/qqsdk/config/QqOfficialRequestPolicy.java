package com.nnm.bot.qqsdk.config;

import java.time.Duration;
import java.util.Objects;

/**
 * Java 独立传输的单次 HTTP 超时、响应体上限和 GET 重试预算。
 *
 * @param timeout 每次请求的最长等待时间
 * @param maxResponseBytes 完整响应体的最大字节数
 * @param getAttempts GET 总尝试次数，包含首次请求
 * @param retryDelay 未提供 Retry-After 时的间隔
 * @param maxRetryDelay 允许服务端指定的最长等待时间
 */
public record QqOfficialRequestPolicy(Duration timeout, int maxResponseBytes, int getAttempts, Duration retryDelay,
    Duration maxRetryDelay) {
    public QqOfficialRequestPolicy {
        Objects.requireNonNull(timeout);
        Objects.requireNonNull(retryDelay);
        Objects.requireNonNull(maxRetryDelay);
        if (timeout.isNegative() || timeout.isZero() || maxResponseBytes < 1 || maxResponseBytes == Integer.MAX_VALUE
            || getAttempts < 1 || retryDelay.isNegative() || maxRetryDelay.compareTo(retryDelay) < 0) {
            throw new IllegalArgumentException("无效的 QQ HTTP 超时、响应限额或重试策略");
        }
    }
}
