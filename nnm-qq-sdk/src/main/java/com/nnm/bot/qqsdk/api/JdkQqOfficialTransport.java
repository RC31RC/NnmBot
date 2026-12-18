package com.nnm.bot.qqsdk.api;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.nnm.bot.qqsdk.config.QqOfficialRequestPolicy;
import com.nnm.bot.qqsdk.constant.QqOfficialErrorCode;
import com.nnm.bot.qqsdk.constant.QqOfficialHttpMethod;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpRequest.BodyPublishers;
import java.net.http.HttpResponse;
import java.net.http.HttpResponse.BodySubscriber;
import java.net.http.HttpResponse.BodySubscribers;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.time.DateTimeException;
import java.time.Duration;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Flow;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import com.fasterxml.jackson.databind.JsonNode;
import java.net.http.HttpRequest.BodyPublisher;
import java.util.concurrent.CompletableFuture;

/** 使用 JDK 客户端访问 QQ。只对幂等 GET 的网络故障、429 及 5xx 执行有限重试。 */
public final class JdkQqOfficialTransport implements QqOfficialTransport {
    private final HttpClient httpClient;
    private final ObjectMapper objectMapper;
    private final QqOfficialRequestPolicy policy;

    /**
     * 创建传输客户端，JDK HttpClient 由调用方关闭。
     *
     * @param httpClient 禁止跟随重定向的 HTTP 客户端
     * @param objectMapper JSON 编解码器
     * @param policy 超时、响应体和重试预算
     */
    public JdkQqOfficialTransport(HttpClient httpClient, ObjectMapper objectMapper, QqOfficialRequestPolicy policy) {
        this.httpClient = Objects.requireNonNull(httpClient);
        this.objectMapper = Objects.requireNonNull(objectMapper);
        this.policy = Objects.requireNonNull(policy);
        if (httpClient.followRedirects() != HttpClient.Redirect.NEVER) {
            throw new IllegalArgumentException("QQ HTTP 客户端须关闭重定向");
        }
    }

    /**
     * requestT。
     *
     * @param method 方法
     * @param uri URI
     * @param headers 标头
     * @param body 正文
     * @param responseType 响应类型
     * @return 匹配或构造出的结果，无法取得时返回 null
     */
    @Override
    public <T> T request(QqOfficialHttpMethod method, URI uri, Map<String, String> headers, Object body,
        Class<T> responseType) {
        HttpRequest.Builder builder =
            HttpRequest.newBuilder(uri).timeout(policy.timeout()).header("Accept", "application/json");
        headers.forEach(builder::header);
        HttpRequest.BodyPublisher publisher = BodyPublishers.noBody();
        if (body != null) {
            try {
                publisher = BodyPublishers.ofByteArray(objectMapper.writeValueAsBytes(body));
            } catch (IOException failure) {
                throw new QqOfficialException(QqOfficialErrorCode.RESPONSE_INVALID, failure);
            }
            builder.header("Content-Type", "application/json");
        }
        HttpResponse<byte[]> response = send(builder.method(method.name(), publisher).build(),
            method == QqOfficialHttpMethod.GET ? policy.getAttempts() : 1);
        if (response.body().length == 0)
            return null;
        try {
            JsonNode jsonNode = objectMapper.readTree(response.body());
            JsonNode errCode = jsonNode.path("err_code");
            if (!errCode.isMissingNode() && errCode.asInt() != 0) {
                throw apiError(response);
            }
            return responseType == Void.class ? null : objectMapper.readerFor(responseType)
                .without(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES).readValue(jsonNode);
        } catch (IOException failure) {
            throw new QqOfficialException(QqOfficialErrorCode.RESPONSE_INVALID, failure);
        }
    }

    /**
     * 返回上传。
     *
     * @param uri URI
     * @param contentType 内容类型
     * @param length 待处理数据的长度
     * @param body 正文
     * @return 上传文本
     */
    @Override
    public String upload(URI uri, String contentType, long length, Body body) {
        if (!"https".equalsIgnoreCase(uri.getScheme()) || uri.getHost() == null || uri.getUserInfo() != null) {
            throw new IllegalArgumentException("QQ 素材上传需要有效的 HTTPS 签名地址");
        }
        BodyPublisher stream = BodyPublishers.ofInputStream(() -> {
            try {
                return body.open();
            } catch (IOException failure) {
                throw new UncheckedIOException(failure);
            }
        });
        HttpRequest httpRequest = HttpRequest.newBuilder(uri).timeout(policy.timeout())
            .header("Content-Type", contentType).PUT(BodyPublishers.fromPublisher(stream, length)).build();
        return send(httpRequest, 1).headers().firstValue("ETag").orElse(null);
    }

    /**
     * 在 QQ 接口的重试及速率策略下发送 HTTP 请求。
     *
     * @param httpRequest 业务输入中的HTTP请求
     * @param attempts 尝试次数
     * @return HTTP响应
     */
    private HttpResponse<byte[]> send(HttpRequest httpRequest, int attempts) {
        for (int attempt = 1;; attempt++) {
            HttpResponse<byte[]> response;
            try {
                response = sendOnce(httpRequest);
            } catch (QqOfficialException failure) {
                if (attempt == attempts || failure.error() != QqOfficialErrorCode.TRANSPORT_FAILED
                    || Thread.currentThread().isInterrupted()) {
                    throw failure;
                }
                pause(policy.retryDelay());
                continue;
            }
            int status = response.statusCode();
            if (status >= 200 && status < 300) {
                return response;
            }
            QqOfficialHttpException failure = apiError(response);
            if (attempt == attempts || (status != 429 && (status < 500 || status >= 600))) {
                throw failure;
            }
            Duration delay = retryAfter(response.headers().firstValue("Retry-After").orElse(null));
            // 服务端要求的等待超出预算时，交还失败给调用方，避免提前重发。
            if (delay.compareTo(policy.maxRetryDelay()) > 0) {
                throw failure;
            }
            pause(delay);
        }
    }

    /**
     * 返回API错误。
     *
     * @param response 当前操作使用的HTTP响应
     * @return QQ 官方HTTP异常
     */
    private QqOfficialHttpException apiError(HttpResponse<byte[]> response) {
        return new QqOfficialHttpException(response.statusCode(), new String(response.body(), StandardCharsets.UTF_8),
            response.headers().firstValue("X-Tps-trace-ID").orElse(null), null);
    }

    /**
     * 执行单次 HTTP 请求，并限制允许收集的响应体长度。
     *
     * @param httpRequest 业务输入中的HTTP请求
     * @return HTTP响应
     */
    private HttpResponse<byte[]> sendOnce(HttpRequest httpRequest) {
        CompletableFuture<HttpResponse<byte[]>> pending =
            httpClient.sendAsync(httpRequest, ignored -> new LimitedBody(policy.maxResponseBytes()));
        try {
            // 等待完整响应体而非只等待响应头，超时取消 HTTP 传输。
            return pending.get(policy.timeout().toNanos(), TimeUnit.NANOSECONDS);
        } catch (InterruptedException failure) {
            pending.cancel(true);
            Thread.currentThread().interrupt();
            throw new QqOfficialException(QqOfficialErrorCode.TRANSPORT_FAILED, failure);
        } catch (TimeoutException failure) {
            pending.cancel(true);
            throw new QqOfficialException(QqOfficialErrorCode.TRANSPORT_FAILED, failure);
        } catch (ExecutionException failure) {
            Throwable cause = failure.getCause();
            if (cause instanceof QqOfficialException qq) {
                throw qq;
            }
            throw new QqOfficialException(QqOfficialErrorCode.TRANSPORT_FAILED, cause);
        }
    }

    /**
     * 返回重试等待时长。
     *
     * @param value 本次操作接收的值
     * @return 时长
     */
    private Duration retryAfter(String value) {
        if (value == null) {
            return policy.retryDelay();
        }
        try {
            if (value.matches("[0-9]{1,12}")) {
                return Duration.ofSeconds(Long.parseLong(value));
            }
            Duration delay =
                Duration.between(ZonedDateTime.now(), ZonedDateTime.parse(value, DateTimeFormatter.RFC_1123_DATE_TIME));
            return delay.isNegative() ? Duration.ZERO : delay;
        } catch (DateTimeException invalid) {
            return policy.retryDelay();
        }
    }

    /**
     * 处理{@code pause}相关状态。
     *
     * @param delay 开始执行前的等待时长
     */
    private void pause(Duration delay) {
        try {
            Thread.sleep(delay);
        } catch (InterruptedException failure) {
            Thread.currentThread().interrupt();
            throw new QqOfficialException(QqOfficialErrorCode.TRANSPORT_FAILED, failure);
        }
    }

    /** 收取字节前检查总量；超限立即取消上游订阅。 */
    private static final class LimitedBody implements BodySubscriber<byte[]> {
        private final BodySubscriber<byte[]> delegate = BodySubscribers.ofByteArray();
        private final int limit;
        private int received;
        private Flow.Subscription subscription;
        private boolean exceeded;

        /**
         * 初始化受限的正文持有的状态与依赖。
         *
         * @param limit 最多处理的条目数
         */
        private LimitedBody(int limit) {
            this.limit = limit;
        }

        /**
         * 获取正文。
         *
         * @return {@code Completion}阶段
         */
        @Override
        public CompletionStage<byte[]> getBody() {
            return delegate.getBody();
        }

        /**
         * 处理{@code Subscribe}事件并更新受限的正文的状态。
         *
         * @param upstream {@code upstream}
         */
        @Override
        public void onSubscribe(Flow.Subscription upstream) {
            subscription = upstream;
            delegate.onSubscribe(upstream);
        }

        /**
         * 累加本次收到的响应块，超出预算时取消订阅。
         *
         * @param items 条目集合
         */
        @Override
        public void onNext(List<ByteBuffer> items) {
            for (ByteBuffer byteBuffer : items) {
                int length = byteBuffer.remaining();
                if (length > limit - received) {
                    exceeded = true;
                    subscription.cancel();
                    delegate.onError(new QqOfficialException(QqOfficialErrorCode.RESPONSE_INVALID));
                    return;
                }
                received += length;
            }
            delegate.onNext(items);
        }

        /**
         * 处理底层连接异常回调，记录失败并更新会话状态。
         *
         * @param failure 触发本次处理的异常或失败原因
         */
        @Override
        public void onError(Throwable failure) {
            if (!exceeded)
                delegate.onError(failure);
        }

        /** 处理完成事件并更新受限的正文的状态。 */
        @Override
        public void onComplete() {
            if (!exceeded)
                delegate.onComplete();
        }
    }
}
