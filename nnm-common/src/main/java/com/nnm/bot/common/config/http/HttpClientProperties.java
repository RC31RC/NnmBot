package com.nnm.bot.common.config.http;

import cn.hutool.core.text.CharSequenceUtil;

import cn.hutool.core.util.ObjUtil;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.net.URI;
import java.time.Duration;
import java.util.Locale;
import java.util.Map;

/**
 * HTTP 客户端配置，可通过 {@code nnm.system.http.*} 在 application-system.yml 中覆盖。
 * <p>
 * 默认值针对「国内访问海外 Warframe API」场景调高，给慢速跨境链路留足时间。
 * </p>
 */
@ConfigurationProperties(prefix = "nnm.system.http")
public class HttpClientProperties {

    /** 连接超时 */
    private Duration connectTimeout = Duration.ofSeconds(10);
    /** 读取超时 */
    private Duration readTimeout = Duration.ofSeconds(30);
    /** GET 请求最大尝试次数（含首次） */
    private int maxAttempts = 3;
    /** 重试基础退避间隔 */
    private Duration retryBackoff = Duration.ofMillis(500);
    /** 单次重试退避上限 */
    private Duration retryMaxBackoff = Duration.ofSeconds(5);
    /** 超过该耗时的请求记录为慢请求 */
    private Duration slowRequestThreshold = Duration.ofSeconds(3);
    /** 是否记录请求和响应内容，默认关闭以避免泄漏凭据或业务数据 */
    private boolean payloadLoggingEnabled = false;
    /** 请求和响应内容的最大日志长度 */
    private int maxPayloadLogLength = 2048;
    /** 文本和字节响应允许读取的最大字节数 */
    private long maxResponseBodyBytes = 16 * 1024 * 1024L;
    /** 文件下载允许写入的最大字节数 */
    private long maxDownloadBytes = 512 * 1024 * 1024L;
    /** 透传请求 ID 的 Header 名称 */
    private String requestIdHeader = "X-Request-Id";
    /** 从 MDC 读取请求 ID 的键名 */
    private String requestIdMdcKey = "requestId";
    /** 透传链路追踪 Header 的名称；没有对应上下文值时不会添加 */
    private String traceHeader = "traceparent";
    /** 从 MDC 读取链路追踪值的键名 */
    private String traceMdcKey = "traceparent";
    /** 是否发布 HTTP 客户端 Micrometer 指标 */
    private boolean metricsEnabled = true;
    /** 声明式代理按小写主机名共享最小请求间隔，默认未设置。 */
    private Map<String, Duration> exchangeRateLimits = Map.of();
    /** 声明式请求最多等待一次共享许可的时间，默认 2 秒。 */
    private Duration exchangeRateLimitWait = Duration.ofSeconds(2);
    /**
     * 是否跳过 SSL 证书校验。仅用于定位本地网络或代理证书问题， 正式环境必须保持关闭。
     */
    private boolean trustAllCerts = false;

    /**
     * 读取连接超时。
     *
     * @return 时长
     */
    public Duration getConnectTimeout() {
        return connectTimeout;
    }

    /**
     * 更新连接超时。
     *
     * @param connectTimeout 本次操作使用的连接超时
     */
    public void setConnectTimeout(Duration connectTimeout) {
        this.connectTimeout = connectTimeout;
    }

    /**
     * 读取读取超时。
     *
     * @return 时长
     */
    public Duration getReadTimeout() {
        return readTimeout;
    }

    /**
     * 更新读取超时。
     *
     * @param readTimeout 本次操作使用的读取超时
     */
    public void setReadTimeout(Duration readTimeout) {
        this.readTimeout = readTimeout;
    }

    /**
     * 读取最大尝试次数。
     *
     * @return 最大尝试次数
     */
    public int getMaxAttempts() {
        return maxAttempts;
    }

    /**
     * 更新最大尝试次数。
     *
     * @param maxAttempts 最大尝试次数
     */
    public void setMaxAttempts(int maxAttempts) {
        this.maxAttempts = maxAttempts;
    }

    /**
     * 读取重试退避时长。
     *
     * @return 时长
     */
    public Duration getRetryBackoff() {
        return retryBackoff;
    }

    /**
     * 更新重试退避时长。
     *
     * @param retryBackoff 本次操作使用的重试退避时长
     */
    public void setRetryBackoff(Duration retryBackoff) {
        this.retryBackoff = retryBackoff;
    }

    /**
     * 读取最长重试退避时长。
     *
     * @return 时长
     */
    public Duration getRetryMaxBackoff() {
        return retryMaxBackoff;
    }

    /**
     * 更新最长重试退避时长。
     *
     * @param retryMaxBackoff 本次操作使用的最长重试退避时长
     */
    public void setRetryMaxBackoff(Duration retryMaxBackoff) {
        this.retryMaxBackoff = retryMaxBackoff;
    }

    /**
     * 读取慢请求阈值。
     *
     * @return 时长
     */
    public Duration getSlowRequestThreshold() {
        return slowRequestThreshold;
    }

    /**
     * 更新慢请求阈值。
     *
     * @param slowRequestThreshold 本次操作使用的慢请求阈值
     */
    public void setSlowRequestThreshold(Duration slowRequestThreshold) {
        this.slowRequestThreshold = slowRequestThreshold;
    }

    /**
     * 判断启用消息体日志是否成立。
     *
     * @return 启用消息体日志是否成立
     */
    public boolean isPayloadLoggingEnabled() {
        return payloadLoggingEnabled;
    }

    /**
     * 更新启用消息体日志。
     *
     * @param payloadLoggingEnabled 启用消息体日志
     */
    public void setPayloadLoggingEnabled(boolean payloadLoggingEnabled) {
        this.payloadLoggingEnabled = payloadLoggingEnabled;
    }

    /**
     * 读取最大载荷日志长度。
     *
     * @return 最大载荷日志长度
     */
    public int getMaxPayloadLogLength() {
        return maxPayloadLogLength;
    }

    /**
     * 更新最大载荷日志长度。
     *
     * @param maxPayloadLogLength 最大载荷日志长度
     */
    public void setMaxPayloadLogLength(int maxPayloadLogLength) {
        this.maxPayloadLogLength = maxPayloadLogLength;
    }

    /**
     * 读取最大响应体字节。
     *
     * @return 最大响应体字节
     */
    public long getMaxResponseBodyBytes() {
        return maxResponseBodyBytes;
    }

    /**
     * 更新最大响应体字节。
     *
     * @param maxResponseBodyBytes 最大响应体字节
     */
    public void setMaxResponseBodyBytes(long maxResponseBodyBytes) {
        this.maxResponseBodyBytes = maxResponseBodyBytes;
    }

    /**
     * 读取最大下载字节数。
     *
     * @return 最大下载字节数
     */
    public long getMaxDownloadBytes() {
        return maxDownloadBytes;
    }

    /**
     * 更新最大下载字节数。
     *
     * @param maxDownloadBytes 最大下载字节数
     */
    public void setMaxDownloadBytes(long maxDownloadBytes) {
        this.maxDownloadBytes = maxDownloadBytes;
    }

    /**
     * 读取请求标识消息头。
     *
     * @return 请求标识消息头文本
     */
    public String getRequestIdHeader() {
        return requestIdHeader;
    }

    /**
     * 更新请求标识消息头。
     *
     * @param requestIdHeader 请求标识消息头
     */
    public void setRequestIdHeader(String requestIdHeader) {
        this.requestIdHeader = requestIdHeader;
    }

    /**
     * 读取请求标识MDC键。
     *
     * @return 对应的读取请求标识MDC键
     */
    public String getRequestIdMdcKey() {
        return requestIdMdcKey;
    }

    /**
     * 更新请求标识MDC键。
     *
     * @param requestIdMdcKey 请求标识MDC键
     */
    public void setRequestIdMdcKey(String requestIdMdcKey) {
        this.requestIdMdcKey = requestIdMdcKey;
    }

    /**
     * 读取跟踪消息头。
     *
     * @return 跟踪消息头文本
     */
    public String getTraceHeader() {
        return traceHeader;
    }

    /**
     * 更新跟踪消息头。
     *
     * @param traceHeader 跟踪消息头
     */
    public void setTraceHeader(String traceHeader) {
        this.traceHeader = traceHeader;
    }

    /**
     * 读取跟踪MDC键。
     *
     * @return 对应的读取跟踪MDC键
     */
    public String getTraceMdcKey() {
        return traceMdcKey;
    }

    /**
     * 更新跟踪MDC键。
     *
     * @param traceMdcKey 跟踪MDC键
     */
    public void setTraceMdcKey(String traceMdcKey) {
        this.traceMdcKey = traceMdcKey;
    }

    /**
     * 判断{@code metrics}启用是否成立。
     *
     * @return {@code metrics}启用是否成立
     */
    public boolean isMetricsEnabled() {
        return metricsEnabled;
    }

    /**
     * 更新{@code metrics}启用。
     *
     * @param metricsEnabled {@code metrics}启用
     */
    public void setMetricsEnabled(boolean metricsEnabled) {
        this.metricsEnabled = metricsEnabled;
    }

    /** @return 需要共享请求限流的主机及对应的最小发起间隔。 */
    public Map<String, Duration> getExchangeRateLimits() {
        return exchangeRateLimits;
    }

    /** @param exchangeRateLimits 以小写主机名为键的声明式请求间隔。 */
    public void setExchangeRateLimits(Map<String, Duration> exchangeRateLimits) {
        this.exchangeRateLimits = Map.copyOf(exchangeRateLimits);
    }

    /** @return 共享限流许可允许等待的时长。 */
    public Duration getExchangeRateLimitWait() {
        return exchangeRateLimitWait;
    }

    /** @param exchangeRateLimitWait 每次请求的许可等待时长。 */
    public void setExchangeRateLimitWait(Duration exchangeRateLimitWait) {
        this.exchangeRateLimitWait = exchangeRateLimitWait;
    }

    /**
     * 判断信任全部证书是否成立。
     *
     * @return 信任全部证书是否成立
     */
    public boolean isTrustAllCerts() {
        return trustAllCerts;
    }

    /**
     * 更新信任全部证书。
     *
     * @param trustAllCerts 信任全部证书
     */
    public void setTrustAllCerts(boolean trustAllCerts) {
        this.trustAllCerts = trustAllCerts;
    }

    /** 校验HTTP客户端的约束，并拒绝不合法的输入或配置。 */
    void validate() {
        requirePositive(connectTimeout, "nnm.system.http.connect-timeout");
        requirePositive(readTimeout, "nnm.system.http.read-timeout");
        if (maxAttempts < 1 || maxAttempts > 10) {
            throw new IllegalArgumentException("nnm.system.http.max-attempts must be between 1 and 10");
        }
        requireNotNegative(retryBackoff, "nnm.system.http.retry-backoff");
        requireNotNegative(retryMaxBackoff, "nnm.system.http.retry-max-backoff");
        if (retryMaxBackoff.compareTo(retryBackoff) < 0) {
            throw new IllegalArgumentException(
                "nnm.system.http.retry-max-backoff must not be shorter than retry-backoff");
        }
        requireNotNegative(slowRequestThreshold, "nnm.system.http.slow-request-threshold");
        validateExchangeRateLimits();
        if (maxPayloadLogLength < 128 || maxPayloadLogLength > 65536) {
            throw new IllegalArgumentException("nnm.system.http.max-payload-log-length must be between 128 and 65536");
        }
        if (maxResponseBodyBytes < 1 || maxResponseBodyBytes > 1024 * 1024 * 1024L) {
            throw new IllegalArgumentException(
                "nnm.system.http.max-response-body-bytes must be between 1 and 1073741824");
        }
        if (maxDownloadBytes < 1 || maxDownloadBytes > 4 * 1024 * 1024 * 1024L) {
            throw new IllegalArgumentException("nnm.system.http.max-download-bytes must be between 1 and 4294967296");
        }
        requireText(requestIdHeader, "nnm.system.http.request-id-header");
        requireText(requestIdMdcKey, "nnm.system.http.request-id-mdc-key");
        requireText(traceHeader, "nnm.system.http.trace-header");
        requireText(traceMdcKey, "nnm.system.http.trace-mdc-key");
    }

    /** 校验声明式代理的共享限流配置，间隔使用整数毫秒。 */
    private void validateExchangeRateLimits() {
        requireNotNegative(exchangeRateLimitWait, "nnm.system.http.exchange-rate-limit-wait");
        if (exchangeRateLimitWait.compareTo(Duration.ofSeconds(2)) > 0) {
            throw new IllegalArgumentException("nnm.system.http.exchange-rate-limit-wait must be at most 2s");
        }
        exchangeRateLimits.forEach((host, interval) -> {
            if (!host.equals(host.toLowerCase(Locale.ROOT)) || !host.equals(URI.create("https://" + host).getHost())
                || interval.compareTo(Duration.ofMillis(1)) < 0 || interval.compareTo(Duration.ofMinutes(1)) > 0
                || interval.getNano() % 1_000_000 != 0) {
                throw new IllegalArgumentException(
                    "nnm.system.http.exchange-rate-limits requires lowercase hosts and intervals of 1ms to 1m");
            }
        });
    }

    /**
     * 校验必需的正面。
     *
     * @param value 本次操作使用的值
     * @param name 用于查找或展示的名称
     */
    private void requirePositive(Duration value, String name) {
        if (ObjUtil.isNull(value) || value.isZero() || value.isNegative()) {
            throw new IllegalArgumentException(name + " must be positive");
        }
    }

    /**
     * 校验必需的不负面。
     *
     * @param value 本次操作使用的值
     * @param name 用于查找或展示的名称
     */
    private void requireNotNegative(Duration value, String name) {
        if (ObjUtil.isNull(value) || value.isNegative()) {
            throw new IllegalArgumentException(name + " must not be negative");
        }
    }

    /**
     * 校验必需的文本。
     *
     * @param value 接受本次校验或规范化的值
     * @param name 用于查找或展示的名称
     */
    private void requireText(String value, String name) {
        if (ObjUtil.isNull(value) || CharSequenceUtil.isBlank(value)) {
            throw new IllegalArgumentException(name + " must not be blank");
        }
    }
}
