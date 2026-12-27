package com.nnm.bot.qqsdk.api;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.nnm.bot.qqsdk.config.QqOfficialRequestPolicy;
import com.nnm.bot.qqsdk.constant.QqOfficialErrorCode;
import com.nnm.bot.qqsdk.constant.QqOfficialHttpMethod;
import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.DateTimeException;
import java.time.Duration;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.TimeUnit;
import java.io.InputStream;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.client.ClientHttpRequest;
import org.springframework.http.client.ClientHttpRequestFactory;
import org.springframework.http.client.ClientHttpResponse;
import org.springframework.http.StreamingHttpOutputMessage;
import org.springframework.web.client.RestClientException;
import java.io.OutputStream;

/** 基于 Spring {@code HttpExchange} 和 ClientHttpRequestFactory 的 QQ 官方传输。 */
public final class QqOfficialSpringTransport implements QqOfficialTransport {

    /** JSON 端点代理，保留上游状态码与响应头供协议层判断。 */
    private final QqOfficialHttpExchange exchange;
    /** 直接向签名地址流式写入素材时使用的请求工厂。 */
    private final ClientHttpRequestFactory clientHttpRequestFactory;
    /** 将 QQ 原始响应绑定为接入方指定的类型。 */
    private final ObjectMapper objectMapper;
    /** 约束读取字节数与 GET 重试次数。 */
    private final QqOfficialRequestPolicy policy;

    /**
     * 创建声明式 JSON 调用和流式签名上传共用的传输。
     *
     * @param exchange 保留错误 HTTP 响应的 JSON 接口代理
     * @param clientHttpRequestFactory 创建签名 PUT 请求的工厂
     * @param objectMapper 响应反序列化器
     * @param policy 响应容量与重试配置
     */
    public QqOfficialSpringTransport(QqOfficialHttpExchange exchange, ClientHttpRequestFactory clientHttpRequestFactory,
        ObjectMapper objectMapper, QqOfficialRequestPolicy policy) {
        this.exchange = Objects.requireNonNull(exchange);
        this.clientHttpRequestFactory = Objects.requireNonNull(clientHttpRequestFactory);
        this.objectMapper = Objects.requireNonNull(objectMapper);
        this.policy = Objects.requireNonNull(policy);
    }

    /**
     * requestT。
     *
     * @param method 方法
     * @param uri URI
     * @param headers 标头
     * @param body 正文
     * @param responseType 响应类型
     * @return T
     */
    @Override
    public <T> T request(QqOfficialHttpMethod method, URI uri, Map<String, String> headers, Object body,
        Class<T> responseType) {
        int attempts = method == QqOfficialHttpMethod.GET ? policy.getAttempts() : 1;
        for (int attempt = 1;; attempt++) {
            try {
                ResponseEntity<String> response = execute(method, uri, headers, body);
                if (!response.getStatusCode().is2xxSuccessful()) {
                    QqOfficialHttpException failure = new QqOfficialHttpException(response.getStatusCode().value(),
                        response.getBody(), response.getHeaders().getFirst("X-Tps-trace-ID"), null);
                    if (attempt < attempts && retryable(failure.status())) {
                        pause(retryAfter(response));
                        continue;
                    }
                    throw failure;
                }
                return decode(response, responseType);
            } catch (QqOfficialHttpException failure) {
                if (attempt < attempts && retryable(failure.status())) {
                    pause(policy.retryDelay());
                    continue;
                }
                throw failure;
            } catch (RestClientException failure) {
                if (attempt < attempts) {
                    pause(policy.retryDelay());
                    continue;
                }
                throw new QqOfficialException(QqOfficialErrorCode.TRANSPORT_FAILED, failure);
            }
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
        if (length < 0) {
            throw new IllegalArgumentException("QQ 素材上传长度不能为负数");
        }
        Objects.requireNonNull(body, "body must not be null");
        try {
            ClientHttpRequest clientHttpRequest = clientHttpRequestFactory.createRequest(uri, HttpMethod.PUT);
            clientHttpRequest.getHeaders().setContentType(MediaType.parseMediaType(contentType));
            clientHttpRequest.getHeaders().setContentLength(length);
            if (clientHttpRequest instanceof StreamingHttpOutputMessage streaming) {
                streaming.setBody(output -> writeBody(body, output));
            } else {
                try (InputStream inputStream = body.open()) {
                    inputStream.transferTo(clientHttpRequest.getBody());
                }
            }
            try (ClientHttpResponse clientHttpResponse = clientHttpRequest.execute()) {
                String responseBody = readResponseBody(clientHttpResponse);
                int status = clientHttpResponse.getStatusCode().value();
                if (status < 200 || status >= 300) {
                    throw new QqOfficialHttpException(status, responseBody,
                        clientHttpResponse.getHeaders().getFirst("X-Tps-trace-ID"), null);
                }
                return clientHttpResponse.getHeaders().getETag();
            }
        } catch (QqOfficialHttpException failure) {
            throw failure;
        } catch (IOException | RuntimeException failure) {
            if (failure instanceof QqOfficialException exception) {
                throw exception;
            }
            throw new QqOfficialException(QqOfficialErrorCode.TRANSPORT_FAILED, failure);
        }
    }

    /**
     * 写入正文。
     *
     * @param body 正文
     * @param outputStream 接收本次输出的目标流
     * @throws IOException 发生读取、写入或传输错误
     */
    private void writeBody(Body body, OutputStream outputStream) throws IOException {
        try (InputStream input = body.open()) {
            input.transferTo(outputStream);
        }
    }

    /**
     * 在响应大小预算内读取 QQ HTTP 响应体。
     *
     * @param clientHttpResponse 当前操作使用的客户端HTTP响应
     * @return 响应体文本
     * @throws IOException 发生读取、写入或传输错误
     */
    private String readResponseBody(ClientHttpResponse clientHttpResponse) throws IOException {
        byte[] body = clientHttpResponse.getBody().readNBytes(policy.maxResponseBytes() + 1);
        if (body.length > policy.maxResponseBytes()) {
            throw new QqOfficialException(QqOfficialErrorCode.RESPONSE_INVALID);
        }
        return new String(body, StandardCharsets.UTF_8);
    }

    /**
     * 执行QQ 官方Spring传输。
     *
     * @param method 方法
     * @param uri URI
     * @param headers 标头
     * @param body 正文
     * @return 包含字符串的响应
     */
    private ResponseEntity<String> execute(QqOfficialHttpMethod method, URI uri, Map<String, String> headers,
        Object body) {
        return switch (method) {
            case GET -> exchange.get(uri, headers);
            case POST -> exchange.post(uri, headers, body);
            case PUT -> exchange.put(uri, headers, body);
            case PATCH -> exchange.patch(uri, headers, body);
            case DELETE -> exchange.delete(uri, headers);
        };
    }

    /**
     * 返回解码。
     *
     * @param response 保留平台追踪标识和实际 HTTP 状态的响应
     * @param responseType 响应类型
     * @return 匹配或构造出的结果，无法取得时返回 null
     */
    private <T> T decode(ResponseEntity<String> response, Class<T> responseType) {
        String body = responseBody(response);
        if (body == null || body.isBlank() || responseType == Void.class) {
            return null;
        }
        try {
            JsonNode jsonNode = objectMapper.readTree(body);
            if (QqOfficialHttpException.hasBusinessError(jsonNode, responseType)) {
                throw new QqOfficialHttpException(response.getStatusCode().value(), body,
                    response.getHeaders().getFirst("X-Tps-trace-ID"), null);
            }
            return objectMapper.readerFor(responseType).without(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
                .readValue(jsonNode);
        } catch (IOException failure) {
            throw new QqOfficialException(QqOfficialErrorCode.RESPONSE_INVALID, failure);
        }
    }

    /**
     * 返回响应体。
     *
     * @param response 当前操作使用的响应{@code Entity}
     * @return 响应体文本
     */
    private String responseBody(ResponseEntity<String> response) {
        String body = response.getBody();
        if (body != null && body.getBytes(StandardCharsets.UTF_8).length > policy.maxResponseBytes()) {
            throw new QqOfficialException(QqOfficialErrorCode.RESPONSE_INVALID);
        }
        return body;
    }

    /**
     * 检查可重试是否满足条件。
     *
     * @param status 状态
     * @return 检查通过时返回 true
     */
    private boolean retryable(int status) {
        return status == 429 || status >= 500 && status < 600;
    }

    /**
     * 返回重试等待时长。
     *
     * @param response 当前操作使用的响应{@code Entity}
     * @return 时长
     */
    private Duration retryAfter(ResponseEntity<String> response) {
        String value = response.getHeaders().getFirst("Retry-After");
        if (value == null || value.isBlank()) {
            return policy.retryDelay();
        }
        try {
            if (value.matches("[0-9]{1,12}")) {
                return Duration.ofSeconds(Long.parseLong(value));
            }
            Duration delay =
                Duration.between(ZonedDateTime.now(), ZonedDateTime.parse(value, DateTimeFormatter.RFC_1123_DATE_TIME));
            return delay.isNegative() ? Duration.ZERO
                : delay.compareTo(policy.maxRetryDelay()) > 0 ? policy.maxRetryDelay() : delay;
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
            TimeUnit.NANOSECONDS.sleep(delay.toNanos());
        } catch (InterruptedException failure) {
            Thread.currentThread().interrupt();
            throw new QqOfficialException(QqOfficialErrorCode.TRANSPORT_FAILED, failure);
        }
    }
}
