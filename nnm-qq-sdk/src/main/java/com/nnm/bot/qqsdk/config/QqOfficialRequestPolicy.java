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
    /**
     * 初始化QQ 官方HTTP 请求策略持有的状态与依赖。
     *
     * @param timeout 允许等待的最长时间
     * @param maxResponseBytes 最大响应字节
     * @param getAttempts 读取尝试次数
     * @param retryDelay 本次操作使用的重试{@code Delay}
     * @param maxRetryDelay 本次操作使用的最大重试{@code Delay}
     */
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
