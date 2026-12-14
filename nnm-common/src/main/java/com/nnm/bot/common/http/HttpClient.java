package com.nnm.bot.common.http;

import cn.hutool.core.text.CharSequenceUtil;

import cn.hutool.core.util.ObjUtil;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.nnm.bot.common.config.http.HttpClientProperties;
import com.nnm.bot.common.retry.RetryBackoff;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.MDC;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.StreamingHttpOutputMessage;
import org.springframework.http.client.ClientHttpRequest;
import org.springframework.http.client.ClientHttpRequestFactory;
import org.springframework.http.client.ClientHttpResponse;
import org.springframework.stereotype.Component;
import org.springframework.util.StreamUtils;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.client.ResourceAccessException;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;

import java.io.IOException;
import java.io.FilterInputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.zip.GZIPInputStream;
import java.net.SocketTimeoutException;
import java.net.URI;
import java.net.http.HttpTimeoutException;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.lang.reflect.Type;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.time.Instant;
import java.time.Duration;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.Map;
import java.util.ArrayList;
import java.util.Objects;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;
import org.springframework.web.client.RestClient.RequestBodySpec;

/**
 * 统一同步 HTTP 客户端。
 *
 * <p>
 * 幂等 GET 对网络异常、超时、5xx 和 429 自动重试；POST 默认不重试， 避免非幂等请求产生重复副作用。
 * </p>
 */
@Slf4j
@Component
public class HttpClient {

    /** 执行标准结果型及类型化 HTTP 请求。 */
    @Resource
    private RestClient restClient;
    /** 为签名上传建立可流式写入的底层 HTTP 请求。 */
    @Resource
    private ClientHttpRequestFactory requestFactory;
    /** 用于需要保留原始响应数据的受限下载。 */
    @Resource(name = "nnmRawHttpClient")
    private java.net.http.HttpClient rawHttpClient;
    /** 执行类型化 JSON 请求和响应的转换。 */
    @Resource
    private ObjectMapper objectMapper;
    /** 提供 HTTP 请求上限、超时、重试与诊断限制。 */
    @Resource
    private HttpClientProperties httpClientProperties;
    /** 启用指标时记录请求结果和耗时。 */
    @Resource
    private ObjectProvider<MeterRegistry> meterRegistryProvider;

    /**
     * 发送不带自定义请求头的 GET 请求。
     *
     * @param url 目标地址
     * @return 状态码、响应正文或传输失败原因
     */
    public HttpResult get(String url) {
        return get(url, HttpHeaders.EMPTY);
    }

    /**
     * 兼容旧的单值 Header 调用方。重复 Header 场景请使用 {@link HttpHeaders} 重载。
     */
    public HttpResult get(String url, Map<String, String> headers) {
        return get(url, toHttpHeaders(headers));
    }

    /**
     * 发送结果型 GET 请求，调用方自行判断状态码。
     */
    public HttpResult get(String url, HttpHeaders headers) {
        String requestUrl = requireUrl(url);
        HttpHeaders requestHeaders = requestHeaders(headers);
        int maxAttempts = Math.max(1, httpClientProperties.getMaxAttempts());
        HttpResult last = null;

        for (int attempt = 1; attempt <= maxAttempts; attempt++) {
            last = doGetResult(requestUrl, requestHeaders);
            if (!last.isRetryable() || attempt == maxAttempts) {
                return last;
            }
            logRetry("GET", requestUrl, attempt, maxAttempts, last.statusCode());
            if (!sleepBackoff(attempt, last.headers())) {
                return last;
            }
        }
        return last;
    }

    /**
     * 执行由 {@code @HttpExchange} 代理构造的 GET 请求。 请求仍复用结果型 GET 的重试、退避、日志和异常转换策略。
     */
    public HttpResult executeGet(String requestUrl, Supplier<ResponseEntity<String>> request) {
        String url = requireUrl(requestUrl);
        Objects.requireNonNull(request, "request must not be null");
        int maxAttempts = Math.max(1, httpClientProperties.getMaxAttempts());
        HttpResult last = null;

        for (int attempt = 1; attempt <= maxAttempts; attempt++) {
            last = executeGetRequest(url, request);
            if (!last.isRetryable() || attempt == maxAttempts) {
                return last;
            }
            logRetry("GET", url, attempt, maxAttempts, last.statusCode());
            if (!sleepBackoff(attempt, last.headers())) {
                return last;
            }
        }
        return last;
    }

    /**
     * 执行一次声明式 GET，供调用方已对请求次数单独限流或调度重试的场景使用。
     *
     * @param requestUrl 用于日志和诊断的请求地址。
     * @param request 由 {@code @HttpExchange} 代理执行的请求。
     * @return 单次请求的响应状态和正文，或转换后的传输异常。
     */
    public HttpResult executeGetOnce(String requestUrl, Supplier<ResponseEntity<String>> request) {
        String url = requireUrl(requestUrl);
        Objects.requireNonNull(request, "request must not be null");
        return executeGetRequest(url, request);
    }

    /**
     * 发起 GET 请求，返回状态码、响应内容和诊断信息。
     *
     * @param url URL
     * @param request 业务输入中的供应函数
     * @return HTTP结果
     */
    private HttpResult executeGetRequest(String url, Supplier<ResponseEntity<String>> request) {
        logRequest("GET", url, null);
        return executeTextResult("GET", url, request);
    }

    /**
     * 执行声明式 GET，并在重试耗尽后将非 2xx 响应转换为统一外部 HTTP 异常。
     *
     * @param requestUrl 用于日志与诊断的请求地址。
     * @param request 由 {@code @HttpExchange} 代理执行的请求。
     * @return 成功响应。
     */
    public HttpResult executeGetOrThrow(String requestUrl, Supplier<ResponseEntity<String>> request) {
        HttpResult httpResult = executeGet(requestUrl, request);
        if (!httpResult.isSuccess()) {
            throw new ExternalHttpException("GET", sanitizeUrl(requireUrl(requestUrl)), httpResult.statusCode(),
                httpResult.body(), httpResult.headers(), httpResult.error());
        }
        return httpResult;
    }

    /** 下载需要保留原始字节的响应，例如官方 PublicExport 的 LZMA 和 JSON 文件。 */
    public ByteResult getBytes(String url, Map<String, String> headers) {
        return getBytes(url, toHttpHeaders(headers));
    }

    /** 受限下载；读取时执行业务字节上限，仅对可重试的 GET 失败重试。 */
    public byte[] getLimitedBytes(String url, Map<String, String> headers, long maxBytes) {
        if (maxBytes < 1 || maxBytes >= Integer.MAX_VALUE) {
            throw new IllegalArgumentException("maxBytes must be positive and less than Integer.MAX_VALUE");
        }
        String requestUrl = requireUrl(url);
        int limit = Math.toIntExact(Math.min(maxBytes, httpClientProperties.getMaxResponseBodyBytes()));
        HttpHeaders requestHeaders = requestHeaders(toHttpHeaders(headers));
        int maxAttempts = Math.max(1, httpClientProperties.getMaxAttempts());
        for (int attempt = 1; attempt <= maxAttempts; attempt++) {
            try {
                return doGetLimitedBytes(requestUrl, requestHeaders, limit);
            } catch (RuntimeException exception) {
                if (!isRetryable(exception) || attempt == maxAttempts) {
                    throw exception;
                }
                logRetry("GET", requestUrl, attempt, maxAttempts, statusCode(exception));
                if (!sleepBackoff(attempt, retryHeaders(exception))) {
                    throw exception;
                }
            }
        }
        throw new IllegalStateException("Unreachable limited GET retry state");
    }

    /**
     * 在字节预算内读取 GET 响应，避免把超限内容留在内存中。
     *
     * @param url URL
     * @param headers 标头
     * @param limit 最多处理的条目数
     * @return 执行读取受限的字节
     */
    private byte[] doGetLimitedBytes(String url, HttpHeaders headers, int limit) {
        logRequest("GET", url, null);
        long startedAt = System.nanoTime();
        try {
            return restClient.get().uri(url).headers(target -> copyHeaders(headers, target))
                .exchange((request, response) -> {
                    if (!hasContentEncoding(response) && response.getHeaders().getContentLength() > limit) {
                        throw new ExternalResponseTooLargeException("GET", sanitizeUrl(url), limit, null);
                    }
                    byte[] body;
                    try (InputStream inputStream = decodedBody(response, url)) {
                        body = inputStream.readNBytes(limit + 1);
                    }
                    if (body.length > limit) {
                        throw new ExternalResponseTooLargeException("GET", sanitizeUrl(url), limit, null);
                    }
                    int status = response.getStatusCode().value();
                    recordMetric("GET", url, status, startedAt);
                    if (!response.getStatusCode().is2xxSuccessful()) {
                        throw new ExternalHttpException("GET", sanitizeUrl(url), status,
                            new String(body, StandardCharsets.UTF_8), response.getHeaders(), null);
                    }
                    return body;
                });
        } catch (RuntimeException exception) {
            throw normalizeAndLog("GET", url, exception, startedAt);
        }
    }

    /**
     * 下载需要保留原始字节的响应。
     */
    public ByteResult getBytes(String url, HttpHeaders headers) {
        String requestUrl = requireUrl(url);
        HttpHeaders requestHeaders = requestHeaders(headers);
        int maxAttempts = Math.max(1, httpClientProperties.getMaxAttempts());
        ByteResult last = null;
        for (int attempt = 1; attempt <= maxAttempts; attempt++) {
            last = doGetBytesResult(requestUrl, requestHeaders);
            if (!last.isRetryable() || attempt == maxAttempts) {
                return last;
            }
            logRetry("GET", requestUrl, attempt, maxAttempts, last.statusCode());
            if (!sleepBackoff(attempt, last.headers())) {
                return last;
            }
        }
        return last;
    }

    /**
     * 流式下载到文件。响应先写入目标文件同目录的临时文件，完整成功后再原子替换目标。 这样既避免大响应一次性进入堆内存，也不会把半截文件暴露给后续解析逻辑。
     */
    public DownloadResult downloadTo(String url, Map<String, String> headers, Path target) {
        return downloadTo(url, toHttpHeaders(headers), target);
    }

    /**
     * 流式下载到文件，并在响应成功后原子替换目标文件。
     */
    public DownloadResult downloadTo(String url, HttpHeaders headers, Path target) {
        return downloadTo(url, headers, target, httpClientProperties.getMaxDownloadBytes());
    }

    /** 成品下载可使用 manifest 字节数收紧上限；不能突破全局下载预算。 */
    public DownloadResult downloadTo(String url, Map<String, String> headers, Path target, long maxBytes) {
        return downloadTo(url, toHttpHeaders(headers), target, maxBytes);
    }

    /**
     * 原样读取响应并流式保存，拒绝额外 HTTP 内容编码；仅用于保留压缩原件的协议。
     *
     * @param url 原始文件 URL。
     * @param headers 请求头；方法强制设置 identity。
     * @param target 成功后原子发布的目标路径。
     * @param maxBytes 允许下载的压缩原件字节上限。
     * @return 下载结果；失败时不覆盖目标文件。
     */
    public DownloadResult downloadRawTo(String url, Map<String, String> headers, Path target, long maxBytes) {
        if (maxBytes < 1)
            throw new IllegalArgumentException("maxBytes must be positive");
        long limit = Math.min(maxBytes, httpClientProperties.getMaxDownloadBytes());
        String requestUrl = requireUrl(url);
        HttpHeaders requestHeaders = requestHeaders(toHttpHeaders(headers));
        requestHeaders.set(HttpHeaders.ACCEPT_ENCODING, "identity");
        Path normalizedTarget = Objects.requireNonNull(target).toAbsolutePath().normalize();
        int attempts = Math.max(1, httpClientProperties.getMaxAttempts());
        DownloadResult last = null;
        for (int attempt = 1; attempt <= attempts; attempt++) {
            last = doRawDownload(requestUrl, requestHeaders, normalizedTarget, limit);
            if (!last.isRetryable() || attempt == attempts || Thread.currentThread().isInterrupted())
                return last;
            logRetry("GET", requestUrl, attempt, attempts, last.statusCode());
            if (!sleepBackoff(attempt, last.headers()))
                return last;
        }
        return last;
    }

    /**
     * 使用支持流式读取的 HTTP 客户端下载响应。
     *
     * @param url URL
     * @param headers 标头
     * @param target 目标
     * @param limit 最多处理的条目数
     * @return 下载结果
     */
    private DownloadResult doRawDownload(String url, HttpHeaders headers, Path target, long limit) {
        long startedAt = System.nanoTime();
        Path temporary = null;
        try {
            HttpRequest.Builder builder =
                HttpRequest.newBuilder(URI.create(url)).timeout(httpClientProperties.getReadTimeout()).GET();
            headers.forEach((name, values) -> values.forEach(value -> builder.header(name, value)));
            HttpResponse<InputStream> response =
                rawHttpClient.send(builder.build(), HttpResponse.BodyHandlers.ofInputStream());
            HttpHeaders responseHeaders = new HttpHeaders();
            response.headers().map().forEach(responseHeaders::put);
            try (InputStream input = response.body()) {
                if (response.statusCode() < 200 || response.statusCode() >= 300) {
                    return new DownloadResult(response.statusCode(), 0, responseHeaders, null);
                }
                if (response.headers().allValues(HttpHeaders.CONTENT_ENCODING).stream()
                    .anyMatch(value -> !CharSequenceUtil.isBlank(value)
                        && !"identity".equalsIgnoreCase(CharSequenceUtil.trim(value)))) {
                    return new DownloadResult(-1, 0, responseHeaders,
                        new IOException("Raw download requires identity Content-Encoding"));
                }
                Files.createDirectories(target.getParent());
                temporary = Files.createTempFile(target.getParent(), "." + target.getFileName() + ".", ".download");
                long size = 0;
                try (OutputStream outputStream = Files.newOutputStream(temporary)) {
                    byte[] buffer = new byte[32 * 1024];
                    int read;
                    while ((read = input.read(buffer)) != -1) {
                        if (read > limit - size) {
                            throw new ExternalResponseTooLargeException("GET", sanitizeUrl(url), limit, null);
                        }
                        outputStream.write(buffer, 0, read);
                        size += read;
                    }
                }
                try (FileChannel channel = FileChannel.open(temporary, StandardOpenOption.WRITE)) {
                    channel.force(true);
                }
                Files.move(temporary, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
                temporary = null;
                recordMetric("GET", url, response.statusCode(), startedAt);
                return new DownloadResult(response.statusCode(), size, responseHeaders, null);
            }
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            return new DownloadResult(-1, 0, HttpHeaders.EMPTY, new IOException("Raw download interrupted", exception));
        } catch (IOException | RuntimeException exception) {
            logFailure("GET", url, -1, exception instanceof RuntimeException runtime ? runtime
                : new IllegalStateException("Raw download failed", exception), startedAt);
            recordMetric("GET", url, -1, startedAt);
            return new DownloadResult(-1, 0, HttpHeaders.EMPTY, exception);
        } finally {
            if (temporary != null) {
                try {
                    Files.deleteIfExists(temporary);
                } catch (IOException exception) {
                    log.warn("Failed to clean raw download temporary file: {}", temporary, exception);
                }
            }
        }
    }

    /**
     * 把下载结果写入指定文件，执行速率与大小预算。
     *
     * @param url URL
     * @param headers 标头
     * @param target 目标
     * @param maxBytes 允许的最大字节数
     * @return 下载结果
     */
    private DownloadResult downloadTo(String url, HttpHeaders headers, Path target, long maxBytes) {
        if (maxBytes < 1)
            throw new IllegalArgumentException("maxBytes must be positive");
        long downloadLimit = Math.min(maxBytes, httpClientProperties.getMaxDownloadBytes());
        String requestUrl = requireUrl(url);
        HttpHeaders requestHeaders = requestHeaders(headers);
        Objects.requireNonNull(target, "target must not be null");
        Path normalizedTarget = target.toAbsolutePath().normalize();
        int maxAttempts = Math.max(1, httpClientProperties.getMaxAttempts());
        DownloadResult last = null;

        for (int attempt = 1; attempt <= maxAttempts; attempt++) {
            last = doDownload(requestUrl, requestHeaders, normalizedTarget, downloadLimit);
            if (!last.isRetryable() || attempt == maxAttempts) {
                return last;
            }
            logRetry("GET", requestUrl, attempt, maxAttempts, last.statusCode());
            if (!sleepBackoff(attempt, last.headers())) {
                return last;
            }
        }
        return last;
    }

    /**
     * 流式下载 UTF-8 文本。先完整写入临时文件，再一次性读取文本，避免 HTTP 客户端 在响应阶段把大 JSON 直接组装为 byte[]，从而暴露截断响应或过高堆内存峰值。
     */
    public TextResult downloadText(String url, Map<String, String> headers) {
        return downloadText(url, toHttpHeaders(headers));
    }

    /**
     * 流式下载 UTF-8 文本。
     */
    public TextResult downloadText(String url, HttpHeaders headers) {
        Path temporary = null;
        try {
            temporary = Files.createTempFile("nnmbot-http-", ".text");
            DownloadResult downloadResult = downloadTo(url, headers, temporary);
            if (!downloadResult.isSuccess()) {
                return new TextResult(downloadResult.statusCode(), null, downloadResult.headers(),
                    downloadResult.bytes(), downloadResult.error());
            }
            String body = Files.readString(temporary, StandardCharsets.UTF_8);
            return new TextResult(downloadResult.statusCode(), body, downloadResult.headers(), downloadResult.bytes(),
                null);
        } catch (IOException | RuntimeException exception) {
            return new TextResult(-1, null, HttpHeaders.EMPTY, 0, exception);
        } finally {
            if (temporary != null) {
                try {
                    Files.deleteIfExists(temporary);
                } catch (IOException cleanupFailure) {
                    log.debug("Could not remove temporary text download {}", temporary, cleanupFailure);
                }
            }
        }
    }

    /**
     * 发送不带自定义请求头的类型化 GET 请求。
     *
     * @param url 目标地址
     * @param responseType 响应类型
     * @param <T> 解码结果类型
     * @return 按指定类型解码的正文
     */
    public <T> T get(String url, Class<T> responseType) {
        return get(url, HttpHeaders.EMPTY, responseType);
    }

    /**
     * 发起类型化 GET 请求。最终失败时抛出明确的外部 HTTP、超时或传输异常。
     */
    public <T> T get(String url, Map<String, String> headers, Class<T> responseType) {
        return get(url, toHttpHeaders(headers), responseType);
    }

    /**
     * 发起类型化 GET 请求。
     */
    public <T> T get(String url, HttpHeaders headers, Class<T> responseType) {
        return getWithRetry(url, headers, responseType);
    }

    /**
     * 发起支持泛型返回值的 GET 请求。
     */
    public <T> T get(String url, Map<String, String> headers, ParameterizedTypeReference<T> responseType) {
        return get(url, toHttpHeaders(headers), responseType);
    }

    /**
     * 发起支持泛型返回值的 GET 请求。
     */
    public <T> T get(String url, HttpHeaders headers, ParameterizedTypeReference<T> responseType) {
        return getWithRetry(url, headers, responseType.getType());
    }

    /**
     * 按请求策略执行 GET，并为可重试失败等待下一次尝试。
     *
     * @param url URL
     * @param headers 标头
     * @param responseType 响应类型
     * @return T
     */
    private <T> T getWithRetry(String url, HttpHeaders headers, Type responseType) {
        String requestUrl = requireUrl(url);
        HttpHeaders requestHeaders = requestHeaders(headers);
        Objects.requireNonNull(responseType, "responseType must not be null");
        int maxAttempts = Math.max(1, httpClientProperties.getMaxAttempts());
        for (int attempt = 1; attempt <= maxAttempts; attempt++) {
            try {
                T result = doGet(requestUrl, requestHeaders, responseType);
                return result;
            } catch (RuntimeException exception) {
                RuntimeException normalized = normalize("GET", requestUrl, exception);
                if (!isRetryable(normalized) || attempt == maxAttempts) {
                    throw normalized;
                }
                logRetry("GET", requestUrl, attempt, maxAttempts, statusCode(normalized));
                if (!sleepBackoff(attempt, retryHeaders(normalized))) {
                    throw normalized;
                }
            }
        }
        throw new IllegalStateException("Unreachable HTTP retry state");
    }

    /**
     * 发起 JSON POST 请求。该方法不自动重试。
     */
    public <T> T postJson(String url, Object body, Map<String, String> headers, Class<T> responseType) {
        return postJson(url, body, toHttpHeaders(headers), responseType);
    }

    /**
     * 发起 JSON POST 请求。POST 不自动重试，避免非幂等请求产生重复副作用。
     */
    public <T> T postJson(String url, Object body, HttpHeaders headers, Class<T> responseType) {
        return postJson(url, body, headers, responseType, responseType);
    }

    /**
     * 发起支持泛型返回值的 JSON POST 请求。该方法不自动重试。
     */
    public <T> T postJson(String url, Object body, Map<String, String> headers,
        ParameterizedTypeReference<T> responseType) {
        return postJson(url, body, toHttpHeaders(headers), responseType);
    }

    /**
     * 发起支持泛型返回值的 JSON POST 请求。
     */
    public <T> T postJson(String url, Object body, HttpHeaders headers, ParameterizedTypeReference<T> responseType) {
        return postJson(url, body, headers, responseType.getType(), responseType);
    }

    /**
     * 返回{@code post}JSON。
     *
     * @param url URL
     * @param body 正文
     * @param headers 标头
     * @param responseType 响应类型
     * @param responseTypeReference 响应类型引用
     * @return T
     */
    private <T> T postJson(String url, Object body, HttpHeaders headers, Type responseType,
        Object responseTypeReference) {
        String requestUrl = requireUrl(url);
        HttpHeaders requestHeaders = requestHeaders(headers);
        Objects.requireNonNull(responseTypeReference, "responseType must not be null");
        String requestBody = serialize("POST", requestUrl, ObjUtil.isNull(body) ? Map.of() : body);
        logRequest("POST", requestUrl, body);
        return executeTypedRequest("POST", requestUrl, responseType,
            () -> restClient.post().uri(requestUrl).contentType(MediaType.APPLICATION_JSON)
                .headers(httpHeaders -> copyHeaders(requestHeaders, httpHeaders)).body(requestBody).retrieve()
                .toEntity(String.class));
    }

    /**
     * 请求已编码的 URI，复用响应限额与错误转换。幂等 GET 沿用退避，其余方法只提交一次。
     *
     * @param method HTTP 方法
     * @param uri 保留路径和查询编码的目标地址
     * @param body JSON 实体，可为空
     * @param headers 请求头
     * @param responseType 响应类型
     * @return 解码后的响应
     */
    public <T> T requestJson(HttpMethod method, URI uri, Object body, Map<String, String> headers,
        Class<T> responseType) {
        String url = requireUrl(uri.toString());
        HttpHeaders requestHeaders = requestHeaders(toHttpHeaders(headers));
        String requestBody = body == null ? null : serialize(method.name(), url, body);
        int attempts = HttpMethod.GET.equals(method) ? Math.max(1, httpClientProperties.getMaxAttempts()) : 1;
        for (int attempt = 1;; attempt++) {
            logRequest(method.name(), url, body);
            try {
                return executeTypedRequest(method.name(), url, responseType, () -> {
                    RequestBodySpec requestBodySpec =
                        restClient.method(method).uri(uri).headers(target -> copyHeaders(requestHeaders, target));
                    if (requestBody != null)
                        requestBodySpec.contentType(MediaType.APPLICATION_JSON).body(requestBody);
                    return requestBodySpec.retrieve().toEntity(String.class);
                });
            } catch (RuntimeException failure) {
                if (attempt == attempts || !isRetryable(failure) || !sleepBackoff(attempt, retryHeaders(failure)))
                    throw failure;
            }
        }
    }

    /**
     * 兼容原有字符串 POST 调用。请求失败不会抛出外部调用异常。
     */
    public HttpResult post(String url, String body, Map<String, String> headers) {
        return post(url, body, toHttpHeaders(headers));
    }

    /**
     * 发送字符串 POST 请求。请求失败不会抛出外部调用异常。
     */
    public HttpResult post(String url, String body, HttpHeaders headers) {
        String requestUrl = requireUrl(url);
        HttpHeaders requestHeaders = requestHeaders(headers);
        logRequest("POST", requestUrl, body);
        return executeTextResult("POST", requestUrl,
            () -> restClient.post().uri(requestUrl).headers(httpHeaders -> copyHeaders(requestHeaders, httpHeaders))
                .body(body).retrieve().toEntity(String.class));
    }

    /** 删除远端资源，不自动重试以免重复执行带副作用的请求。 */
    public HttpResult delete(String url, Map<String, String> headers) {
        String requestUrl = requireUrl(url);
        HttpHeaders requestHeaders = requestHeaders(toHttpHeaders(headers));
        logRequest("DELETE", requestUrl, null);
        return executeTextResult("DELETE", requestUrl, () -> restClient.delete().uri(requestUrl)
            .headers(httpHeaders -> copyHeaders(requestHeaders, httpHeaders)).retrieve().toEntity(String.class));
    }

    /**
     * 发送原始字节 PUT。预签名上传不自动重试，避免网络结果不明确时重复写入同一分片。
     */
    public HttpResult putBytes(String url, byte[] body, Map<String, String> headers) {
        return putBytes(url, body, toHttpHeaders(headers));
    }

    /**
     * 发送原始字节 PUT，按原样发送已编码的预签名 URI。
     */
    public HttpResult putBytes(String url, byte[] body, HttpHeaders headers) {
        String requestUrl = requireUrl(url);
        HttpHeaders requestHeaders = requestHeaders(headers);
        Objects.requireNonNull(body, "body must not be null");
        logRequest("PUT", requestUrl, null);
        return executeTextResult("PUT", requestUrl,
            () -> restClient.put().uri(URI.create(requestUrl)).contentType(MediaType.APPLICATION_OCTET_STREAM)
                .headers(httpHeaders -> copyHeaders(requestHeaders, httpHeaders)).body(body).retrieve()
                .toEntity(String.class));
    }

    /**
     * 按精确字节数写入一次预签名 PUT，保留 URI 编码以及结果型调用的 HTTP 诊断。
     *
     * @param url 预签名上传地址
     * @param size 请求正文的字节数
     * @param body 同步写入正文的回调，不持有请求输出流
     * @return HTTP 响应或传输异常
     */
    public HttpResult putStream(String url, long size, StreamingHttpOutputMessage.Body body) {
        String requestUrl = requireUrl(url);
        logRequest("PUT", requestUrl, null);
        return executeTextResult("PUT", requestUrl, () -> streamPut(requestUrl, size, body));
    }

    /**
     * 返回流{@code Put}。
     *
     * @param url URL
     * @param size 本次处理的数据规模
     * @param body 正文
     * @return 包含字符串的响应
     */
    private ResponseEntity<String> streamPut(String url, long size, StreamingHttpOutputMessage.Body body) {
        try {
            ClientHttpRequest clientHttpRequest = requestFactory.createRequest(URI.create(url), HttpMethod.PUT);
            copyHeaders(requestHeaders(HttpHeaders.EMPTY), clientHttpRequest.getHeaders());
            clientHttpRequest.getHeaders().setContentType(MediaType.APPLICATION_OCTET_STREAM);
            clientHttpRequest.getHeaders().setContentLength(size);
            // ClientHttpRequestInterceptor 会聚合请求正文；这里直接使用同一传输工厂，只限制响应。
            if (clientHttpRequest instanceof StreamingHttpOutputMessage streaming) {
                streaming.setBody(body);
            } else {
                body.writeTo(clientHttpRequest.getBody());
            }
            try (ClientHttpResponse clientHttpResponse = new ResponseSizeLimitInterceptor(httpClientProperties)
                .limit(clientHttpRequest, clientHttpRequest.execute())) {
                return ResponseEntity.status(clientHttpResponse.getStatusCode())
                    .headers(clientHttpResponse.getHeaders())
                    .body(StreamUtils.copyToString(clientHttpResponse.getBody(), StandardCharsets.UTF_8));
            }
        } catch (IOException failure) {
            throw new ResourceAccessException("流式上传失败", failure);
        }
    }

    /**
     * 返回执行读取结果。
     *
     * @param url URL
     * @param headers 标头
     * @return HTTP结果
     */
    private HttpResult doGetResult(String url, HttpHeaders headers) {
        logRequest("GET", url, null);
        return executeTextResult("GET", url, () -> restClient.get().uri(url)
            .headers(httpHeaders -> copyHeaders(headers, httpHeaders)).retrieve().toEntity(String.class));
    }

    /**
     * 结果型调用在此统一把 HTTP 状态和传输异常转换为值对象，调用方自行决定业务语义。
     */
    private HttpResult executeTextResult(String method, String url, Supplier<ResponseEntity<String>> request) {
        long startedAt = System.nanoTime();
        try {
            ResponseEntity<String> response = request.get();
            ensureResponseBodySize(method, url, response.getBody());
            logResponse(method, url, response, startedAt);
            recordMetric(method, url, response.getStatusCode().value(), startedAt);
            return new HttpResult(response.getStatusCode().value(), response.getBody(), response.getHeaders(), null);
        } catch (RestClientResponseException exception) {
            ensureResponseBodySize(method, url, exception.getResponseBodyAsByteArray());
            logFailure(method, url, exception.getStatusCode().value(), exception, startedAt);
            recordMetric(method, url, exception.getStatusCode().value(), startedAt);
            return new HttpResult(exception.getStatusCode().value(), exception.getResponseBodyAsString(),
                exception.getResponseHeaders(), exception);
        } catch (RuntimeException exception) {
            logFailure(method, url, -1, exception, startedAt);
            recordMetric(method, url, -1, startedAt);
            return new HttpResult(-1, null, exception);
        }
    }

    /**
     * 返回执行读取字节结果。
     *
     * @param url URL
     * @param headers 标头
     * @return 字节结果
     */
    private ByteResult doGetBytesResult(String url, HttpHeaders headers) {
        logRequest("GET", url, null);
        long startedAt = System.nanoTime();
        try {
            ResponseEntity<byte[]> response = restClient.get().uri(url)
                .headers(httpHeaders -> copyHeaders(headers, httpHeaders)).retrieve().toEntity(byte[].class);
            ensureResponseBodySize("GET", url, response.getBody());
            logResponse("GET", url, response, startedAt);
            recordMetric("GET", url, response.getStatusCode().value(), startedAt);
            return new ByteResult(response.getStatusCode().value(), response.getBody(), response.getHeaders(), null);
        } catch (RestClientResponseException exception) {
            ensureResponseBodySize("GET", url, exception.getResponseBodyAsByteArray());
            logFailure("GET", url, exception.getStatusCode().value(), exception, startedAt);
            recordMetric("GET", url, exception.getStatusCode().value(), startedAt);
            return new ByteResult(exception.getStatusCode().value(), null, exception.getResponseHeaders(), exception);
        } catch (RuntimeException exception) {
            logFailure("GET", url, -1, exception instanceof RuntimeException runtime ? runtime
                : new IllegalStateException("Raw download failed", exception), startedAt);
            recordMetric("GET", url, -1, startedAt);
            return new ByteResult(-1, null, exception);
        }
    }

    /**
     * 判断是否存在内容编码。
     *
     * @param response 当前操作使用的客户端HTTP响应
     * @return 是否存在内容编码
     */
    private static boolean hasContentEncoding(ClientHttpResponse response) {
        String encoding = response.getHeaders().getFirst(HttpHeaders.CONTENT_ENCODING);
        return encoding != null && !CharSequenceUtil.isBlank(encoding)
            && !"identity".equalsIgnoreCase(CharSequenceUtil.trim(encoding));
    }

    /**
     * 按响应的 Content-Encoding 逐层解码一般下载响应；原件下载使用独立入口跳过此处理。
     */
    private InputStream decodedBody(ClientHttpResponse response, String url) throws IOException {
        InputStream input;
        try {
            input = response.getBody();
        } catch (IOException exception) {
            throw transportFailure(url, exception);
        }
        String encoding = response.getHeaders().getFirst(HttpHeaders.CONTENT_ENCODING);
        if (encoding == null || CharSequenceUtil.isBlank(encoding)) {
            return transportInput(input, url);
        }
        String[] encodings = encoding.split(",");
        for (int index = encodings.length - 1; index >= 0; index--) {
            String value = CharSequenceUtil.trim(encodings[index]);
            if (CharSequenceUtil.isEmpty(value) || CharSequenceUtil.equalsIgnoreCase("identity", value)) {
                continue;
            }
            if (!CharSequenceUtil.equalsIgnoreCase("gzip", value)) {
                throw new ExternalTransportException("GET", sanitizeUrl(url),
                    new IOException("Unsupported Content-Encoding: " + value));
            }
            try {
                input = new GZIPInputStream(input);
            } catch (IOException exception) {
                throw transportFailure(url, exception);
            }
        }
        return transportInput(input, url);
    }

    /**
     * 打开可消费的上传流，并在传输层读取时传播源头错误。
     *
     * @param input 供本次操作读取的输入源
     * @param url URL
     * @return 供调用方继续使用并关闭的流
     */
    private InputStream transportInput(InputStream input, String url) {
        return new FilterInputStream(input) {
            /**
             * 读取HTTP客户端。
             *
             * @return 读取
             * @throws IOException 发生读取、写入或传输错误
             */
            @Override
            public int read() throws IOException {
                try {
                    return super.read();
                } catch (IOException exception) {
                    throw transportFailure(url, exception);
                }
            }

            /**
             * 读取HTTP客户端。
             *
             * @param bytes 字节
             * @param offset 开始读取的偏移量
             * @param length 待处理数据的长度
             * @return 读取
             * @throws IOException 发生读取、写入或传输错误
             */
            @Override
            public int read(byte[] bytes, int offset, int length) throws IOException {
                try {
                    return super.read(bytes, offset, length);
                } catch (IOException exception) {
                    throw transportFailure(url, exception);
                }
            }

            /**
             * 释放HTTP客户端持有的资源。
             *
             * @throws IOException 发生读取、写入或传输错误
             */
            @Override
            public void close() throws IOException {
                try {
                    super.close();
                } catch (IOException exception) {
                    throw transportFailure(url, exception);
                }
            }
        };
    }

    /**
     * 将底层传输异常统一为 HTTP 调用方可识别的失败。
     *
     * @param url URL
     * @param cause 提供底层诊断的原始异常
     * @return 外部传输异常
     */
    private ExternalTransportException transportFailure(String url, IOException cause) {
        return new ExternalTransportException("GET", sanitizeUrl(url), cause);
    }

    /**
     * 返回执行下载。
     *
     * @param url URL
     * @param headers 标头
     * @param target 目标
     * @param downloadLimit 下载上限
     * @return 下载结果
     */
    private DownloadResult doDownload(String url, HttpHeaders headers, Path target, long downloadLimit) {
        logRequest("GET", url, null);
        long startedAt = System.nanoTime();
        Path temporary = null;
        try {
            Files.createDirectories(target.getParent());
            temporary = Files.createTempFile(target.getParent(), "." + target.getFileName() + ".", ".download");
            Path temporaryFile = temporary;
            DownloadResult result =
                restClient.get().uri(url).attribute(ResponseSizeLimitInterceptor.STREAMING_DOWNLOAD, true)
                    .headers(httpHeaders -> copyHeaders(headers, httpHeaders)).exchange((request, response) -> {
                        int statusCode = response.getStatusCode().value();
                        HttpHeaders responseHeaders = copyHeaders(response.getHeaders());
                        if (statusCode < 200 || statusCode >= 300) {
                            drainAndCheck(response, url, httpClientProperties.getMaxResponseBodyBytes());
                            return new DownloadResult(statusCode, 0, responseHeaders, null);
                        }
                        long bytes = 0;
                        try (InputStream input = decodedBody(response, url);
                            OutputStream output = Files.newOutputStream(temporaryFile,
                                StandardOpenOption.TRUNCATE_EXISTING, StandardOpenOption.WRITE)) {
                            byte[] buffer = new byte[32 * 1024];
                            int read;
                            while ((read = input.read(buffer)) >= 0) {
                                if (read == 0) {
                                    continue;
                                }
                                if (bytes > downloadLimit - read) {
                                    throw new ExternalResponseTooLargeException("GET", sanitizeUrl(url), downloadLimit,
                                        null);
                                }
                                output.write(buffer, 0, read);
                                bytes += read;
                            }
                        }
                        return new DownloadResult(statusCode, bytes, responseHeaders, null);
                    });
            if (result.isSuccess()) {
                try (FileChannel channel = FileChannel.open(temporary, StandardOpenOption.WRITE)) {
                    channel.force(true);
                }
                // 不支持原子替换时直接失败，不能降级为可能损坏原文件的覆盖写入。
                Files.move(temporary, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
                temporary = null;
            }
            log.debug("[GET] <<< url={}, status={}, bytes={}, elapsedMs={}", sanitizeUrl(url), result.statusCode(),
                result.bytes(), TimeUnit.NANOSECONDS.toMillis(elapsedNanos(startedAt)));
            recordMetric("GET", url, result.statusCode(), startedAt);
            return result;
        } catch (IOException | RuntimeException exception) {
            DownloadResult result = new DownloadResult(-1, 0, HttpHeaders.EMPTY, exception);
            RuntimeException failure = exception instanceof RuntimeException runtime ? runtime
                : new IllegalStateException("Streaming download failed", exception);
            logFailure("GET", url, -1, failure, startedAt);
            recordMetric("GET", url, -1, startedAt);
            return result;
        } finally {
            if (temporary != null) {
                try {
                    Files.deleteIfExists(temporary);
                } catch (IOException cleanupFailure) {
                    log.debug("Could not remove temporary download {}", temporary, cleanupFailure);
                }
            }
        }
    }

    /**
     * 返回执行读取。
     *
     * @param url URL
     * @param headers 标头
     * @param responseType 响应类型
     * @return T
     */
    private <T> T doGet(String url, HttpHeaders headers, Type responseType) {
        logRequest("GET", url, null);
        return executeTypedRequest("GET", url, responseType, () -> restClient.get().uri(url)
            .headers(httpHeaders -> copyHeaders(headers, httpHeaders)).retrieve().toEntity(String.class));
    }

    /**
     * 类型化调用在此统一记录耗时并转换外部 HTTP、超时、传输和载荷异常。
     */
    private <T> T executeTypedRequest(String method, String url, Type responseType,
        Supplier<ResponseEntity<String>> request) {
        long startedAt = System.nanoTime();
        try {
            ResponseEntity<String> response = request.get();
            ensureResponseBodySize(method, url, response.getBody());
            logResponse(method, url, response, startedAt);
            T result = deserialize(method, url, response.getBody(), responseType);
            recordMetric(method, url, response.getStatusCode().value(), startedAt);
            return result;
        } catch (RuntimeException exception) {
            throw normalizeAndLog(method, url, exception, startedAt);
        }
    }

    /**
     * 整理请求上下文，并记录不含敏感参数的诊断信息。
     *
     * @param method 方法
     * @param url URL
     * @param exception 触发本次处理的异常或失败原因
     * @param startedAt 开始时刻时间
     * @return 运行时异常
     */
    private RuntimeException normalizeAndLog(String method, String url, RuntimeException exception, long startedAt) {
        RuntimeException normalized = normalize(method, url, exception);
        logFailure(method, url, statusCode(normalized), normalized, startedAt);
        recordMetric(method, url, statusCode(normalized), startedAt);
        return normalized;
    }

    /**
     * 返回规范化。
     *
     * @param method 方法
     * @param url URL
     * @param exception 触发本次处理的异常或失败原因
     * @return 运行时异常
     */
    private RuntimeException normalize(String method, String url, RuntimeException exception) {
        // 消息转换器可能包装读取异常，超限不能被误判为可重试的网络故障。
        for (Throwable cause = exception; cause != null; cause = cause.getCause()) {
            if (cause instanceof ExternalResponseTooLargeException tooLarge) {
                return tooLarge;
            }
        }
        if (exception instanceof ExternalHttpException || exception instanceof ExternalTimeoutException
            || exception instanceof ExternalTransportException || exception instanceof ExternalPayloadException
            || exception instanceof ExternalResponseTooLargeException) {
            return exception;
        }
        String safeUrl = sanitizeUrl(url);
        if (exception instanceof RestClientResponseException responseException) {
            return new ExternalHttpException(method, safeUrl, responseException.getStatusCode().value(),
                truncate(responseException.getResponseBodyAsString()), responseException.getResponseHeaders(),
                exception);
        }
        if (containsCause(exception, HttpTimeoutException.class)
            || containsCause(exception, SocketTimeoutException.class)) {
            return new ExternalTimeoutException(method, safeUrl, exception);
        }
        return new ExternalTransportException(method, safeUrl, exception);
    }

    /**
     * 返回{@code serialize}。
     *
     * @param method 方法
     * @param url URL
     * @param body 正文
     * @return {@code serialize}文本
     */
    private String serialize(String method, String url, Object body) {
        if (body instanceof String stringBody) {
            return stringBody;
        }
        try {
            return objectMapper.writeValueAsString(body);
        } catch (JsonProcessingException exception) {
            throw new ExternalPayloadException(method, sanitizeUrl(url), "serialization", exception);
        }
    }

    /**
     * 返回{@code deserialize}。
     *
     * @param method 方法
     * @param url URL
     * @param body 正文
     * @param responseType 响应类型
     * @return 匹配或构造出的结果，无法取得时返回 null
     */
    private <T> T deserialize(String method, String url, String body, Type responseType) {
        if (responseType == Void.class || responseType == void.class || CharSequenceUtil.isBlank(body)) {
            return null;
        }
        if (responseType == String.class) {
            @SuppressWarnings("unchecked")
            T result = (T)body;
            return result;
        }
        try {
            return objectMapper.readValue(body, objectMapper.getTypeFactory().constructType(responseType));
        } catch (JsonProcessingException exception) {
            throw new ExternalPayloadException(method, sanitizeUrl(url), "deserialization", exception);
        }
    }

    /**
     * 记录请求。
     *
     * @param method 方法
     * @param url URL
     * @param payload 载荷
     */
    private void logRequest(String method, String url, Object payload) {
        log.debug("[{}] >>> url={}", method, sanitizeUrl(url));
        if (httpClientProperties.isPayloadLoggingEnabled() && ObjUtil.isNotNull(payload) && log.isDebugEnabled()) {
            log.debug("[{}] >>> payload={}", method, truncate(String.valueOf(payload)));
        }
    }

    /**
     * 记录响应。
     *
     * @param method 方法
     * @param url URL
     * @param response 当前操作使用的响应{@code Entity}
     * @param startedAt 开始时刻时间
     */
    private void logResponse(String method, String url, ResponseEntity<?> response, long startedAt) {
        long elapsedNanos = elapsedNanos(startedAt);
        long elapsedMillis = TimeUnit.NANOSECONDS.toMillis(elapsedNanos);
        if (!httpClientProperties.getSlowRequestThreshold().isZero()
            && elapsedNanos >= httpClientProperties.getSlowRequestThreshold().toNanos()) {
            log.warn("[{}] <<< url={}, status={}, elapsedMs={}", method, sanitizeUrl(url),
                response.getStatusCode().value(), elapsedMillis);
        } else {
            log.debug("[{}] <<< url={}, status={}, elapsedMs={}", method, sanitizeUrl(url),
                response.getStatusCode().value(), elapsedMillis);
        }
        if (httpClientProperties.isPayloadLoggingEnabled() && ObjUtil.isNotNull(response.getBody())
            && log.isDebugEnabled()) {
            log.debug("[{}] <<< payload={}", method, truncate(String.valueOf(response.getBody())));
        }
    }

    /**
     * 记录失败。
     *
     * @param method 方法
     * @param url URL
     * @param statusCode 状态码
     * @param exception 触发本次处理的异常或失败原因
     * @param startedAt 开始时刻时间
     */
    private void logFailure(String method, String url, int statusCode, RuntimeException exception, long startedAt) {
        if (statusCode == 404) {
            log.debug("[{}] <<< url={}, status=404, elapsedMs={}", method, sanitizeUrl(url),
                TimeUnit.NANOSECONDS.toMillis(elapsedNanos(startedAt)));
            return;
        }
        Throwable cause = mostSpecificCause(exception);
        log.warn("[{}] <<< url={}, status={}, elapsedMs={}, error={}, cause={}, message={}", method, sanitizeUrl(url),
            statusCode, TimeUnit.NANOSECONDS.toMillis(elapsedNanos(startedAt)), exception.getClass().getSimpleName(),
            cause.getClass().getSimpleName(), safeFailureMessage(cause.getMessage(), url));
        log.debug("[{}] external HTTP failure details", method, exception);
    }

    /**
     * 找到最底层异常，WARN 日志可以直接区分连接超时、读取超时、TLS 和 DNS 等问题。
     */
    static Throwable mostSpecificCause(Throwable throwable) {
        Throwable current = Objects.requireNonNull(throwable, "throwable must not be null");
        while (current.getCause() != null && current.getCause() != current) {
            current = current.getCause();
        }
        return current;
    }

    /**
     * 异常消息可能包含完整请求地址，因此写入日志前统一移除查询参数、片段和换行。
     */
    static String safeFailureMessage(String message, String requestUrl) {
        return HttpDiagnostics.safeFailureMessage(message, requestUrl);
    }

    /**
     * 记录重试。
     *
     * @param method 方法
     * @param url URL
     * @param attempt 尝试
     * @param maxAttempts 最大尝试次数
     * @param statusCode 状态码
     */
    private void logRetry(String method, String url, int attempt, int maxAttempts, int statusCode) {
        log.warn("[{}] url={} attempt={}/{} failed(status={}), retrying", method, sanitizeUrl(url), attempt,
            maxAttempts, statusCode);
    }

    /**
     * 检查等待退避是否满足条件。
     *
     * @param attempt 尝试
     * @param responseHeaders 响应头
     * @return 检查通过时返回 true
     */
    private boolean sleepBackoff(int attempt, HttpHeaders responseHeaders) {
        try {
            Duration exponential = RetryBackoff.exponential(httpClientProperties.getRetryBackoff(),
                httpClientProperties.getRetryMaxBackoff(), attempt);
            Duration retryAfter = retryAfter(responseHeaders, Instant.now());
            if (retryAfter != null && retryAfter.compareTo(httpClientProperties.getRetryMaxBackoff()) > 0) {
                // 上游要求的等待超出本次同步调用预算时停止重试，不能提前再请求。
                return false;
            }
            Duration wait = retryAfter == null || retryAfter.compareTo(exponential) < 0 ? exponential : retryAfter;
            Thread.sleep(wait.toMillis());
            return true;
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            return false;
        }
    }

    /**
     * 去除诊断 URL 中的敏感部分。
     *
     * @param url URL
     * @return 构造或解析后的地址
     */
    static String sanitizeUrl(String url) {
        return HttpDiagnostics.safeUrl(url);
    }

    /**
     * 返回{@code truncate}。
     *
     * @param value 本次操作接收的值
     * @return {@code truncate}文本
     */
    private String truncate(String value) {
        if (ObjUtil.isNull(value)) {
            return "";
        }
        int maxLength = httpClientProperties.getMaxPayloadLogLength();
        if (value.length() <= maxLength) {
            return value;
        }
        return value.substring(0, maxLength) + "...(truncated, total=" + value.length() + ")";
    }

    /**
     * 校验必需的URL。
     *
     * @param url URL
     * @return 构造或解析后的地址
     */
    private static String requireUrl(String url) {
        if (CharSequenceUtil.isBlank(url)) {
            throw new IllegalArgumentException("url must not be blank");
        }
        return url;
    }

    /**
     * 返回请求头。
     *
     * @param headers 标头
     * @return HTTP标头
     */
    private HttpHeaders requestHeaders(HttpHeaders headers) {
        HttpHeaders httpHeaders = new HttpHeaders();
        copyHeaders(headers, httpHeaders);
        if (httpHeaders.getFirst(httpClientProperties.getRequestIdHeader()) == null) {
            String requestId = MDC.get(httpClientProperties.getRequestIdMdcKey());
            if (CharSequenceUtil.isNotBlank(requestId)) {
                httpHeaders.set(httpClientProperties.getRequestIdHeader(), requestId);
            }
        }
        if (httpHeaders.getFirst(httpClientProperties.getTraceHeader()) == null) {
            String trace = MDC.get(httpClientProperties.getTraceMdcKey());
            if (CharSequenceUtil.isNotBlank(trace)) {
                httpHeaders.set(httpClientProperties.getTraceHeader(), trace);
            }
        }
        return httpHeaders;
    }

    /**
     * 将当前数据转换为HTTP标头。
     *
     * @param headers 标头
     * @return HTTP标头
     */
    private static HttpHeaders toHttpHeaders(Map<String, String> headers) {
        HttpHeaders result = new HttpHeaders();
        if (headers != null) {
            headers.forEach((name, value) -> {
                if (name != null && value != null) {
                    result.add(name, value);
                }
            });
        }
        return result;
    }

    /**
     * 复制标头。
     *
     * @param source 业务输入中的HTTP标头
     * @return HTTP标头
     */
    private static HttpHeaders copyHeaders(HttpHeaders source) {
        HttpHeaders result = new HttpHeaders();
        copyHeaders(source, result);
        return immutableHeaders(result);
    }

    /**
     * 复制标头。
     *
     * @param source 业务输入中的HTTP标头
     * @param target 当前操作使用的HTTP标头
     */
    private static void copyHeaders(HttpHeaders source, HttpHeaders target) {
        if (source != null && !source.isEmpty()) {
            source.forEach((name, values) -> target.put(name, new ArrayList<>(values)));
        }
    }

    /**
     * 返回不可变标头。
     *
     * @param headers 标头
     * @return HTTP标头
     */
    private static HttpHeaders immutableHeaders(HttpHeaders headers) {
        if (headers == null || headers.isEmpty()) {
            return HttpHeaders.EMPTY;
        }
        HttpHeaders copy = new HttpHeaders();
        copyHeaders(headers, copy);
        return HttpHeaders.readOnlyHttpHeaders(copy);
    }

    /**
     * 检查响应体是否在允许读取的字节范围内。
     *
     * @param method 方法
     * @param url URL
     * @param body 正文
     */
    private void ensureResponseBodySize(String method, String url, String body) {
        if (body == null) {
            return;
        }
        ensureResponseBodySize(method, url, body.getBytes(StandardCharsets.UTF_8));
    }

    /**
     * 检查响应体是否在允许读取的字节范围内。
     *
     * @param method 方法
     * @param url URL
     * @param body 正文
     */
    private void ensureResponseBodySize(String method, String url, byte[] body) {
        if (body != null && body.length > httpClientProperties.getMaxResponseBodyBytes()) {
            throw new ExternalResponseTooLargeException(method, sanitizeUrl(url),
                httpClientProperties.getMaxResponseBodyBytes(), null);
        }
    }

    /**
     * 逐段消费响应并累计实际字节数，超过读取预算时终止。
     *
     * @param response 当前操作使用的客户端HTTP响应
     * @param url URL
     * @param maxBytes 允许的最大字节数
     * @throws IOException 发生读取、写入或传输错误
     */
    private void drainAndCheck(ClientHttpResponse response, String url, long maxBytes) throws IOException {
        long contentLength = response.getHeaders().getContentLength();
        if (contentLength > maxBytes) {
            throw new ExternalResponseTooLargeException("GET", sanitizeUrl(url), maxBytes, null);
        }
        long bytes = 0;
        byte[] buffer = new byte[8192];
        int read;
        try (InputStream input = response.getBody()) {
            while ((read = input.read(buffer)) >= 0) {
                if (read == 0) {
                    continue;
                }
                bytes += read;
                if (bytes > maxBytes) {
                    throw new ExternalResponseTooLargeException("GET", sanitizeUrl(url), maxBytes, null);
                }
            }
        }
    }

    /**
     * 保留决定是否重试所需的响应标头。
     *
     * @param exception 触发本次处理的异常或失败原因
     * @return HTTP标头
     */
    private static HttpHeaders retryHeaders(RuntimeException exception) {
        if (exception instanceof ExternalHttpException httpException) {
            return httpException.getResponseHeaders();
        }
        return HttpHeaders.EMPTY;
    }

    /**
     * 读取服务端提供的重试等待提示。
     *
     * @param headers 响应头
     * @param now 用于换算绝对重试时刻的当前时间
     * @return 等待时长，未提供有效值时返回 null
     */
    private static Duration retryAfter(HttpHeaders headers, Instant now) {
        if (headers == null) {
            return null;
        }
        String value = headers.getFirst(HttpHeaders.RETRY_AFTER);
        if (CharSequenceUtil.isBlank(value)) {
            return null;
        }
        try {
            long seconds = Long.parseLong(CharSequenceUtil.trim(value));
            if (seconds < 0) {
                return null;
            }
            return Duration.ofSeconds(seconds);
        } catch (NumberFormatException ignored) {
            try {
                Instant retryAt = ZonedDateTime.parse(value, DateTimeFormatter.RFC_1123_DATE_TIME).toInstant();
                Duration delay = Duration.between(now, retryAt);
                return delay.isNegative() ? Duration.ZERO : delay;
            } catch (DateTimeParseException ignoredDate) {
                return null;
            }
        }
    }

    /** 每次实际请求记一条指标，包含失败尝试，不包含重试间隔。 */
    private void recordMetric(String method, String url, int statusCode, long startedAt) {
        if (!httpClientProperties.isMetricsEnabled()) {
            return;
        }
        meterRegistryProvider.ifAvailable(registry -> {
            String host;
            try {
                host = URI.create(url).getHost();
            } catch (IllegalArgumentException exception) {
                host = null;
            }
            String outcome =
                statusCode >= 200 && statusCode < 300 ? "success" : statusCode < 0 ? "transport_error" : "http_error";
            Timer.builder("nnm.http.client.requests").tag("method", method).tag("host", host == null ? "unknown" : host)
                .tag("status", String.valueOf(statusCode)).tag("outcome", outcome).register(registry)
                .record(Duration.ofNanos(elapsedNanos(startedAt)));
        });
    }

    /**
     * 判断可重试是否成立。
     *
     * @param exception 触发本次处理的异常或失败原因
     * @return 可重试是否成立
     */
    private static boolean isRetryable(RuntimeException exception) {
        return exception instanceof ExternalTimeoutException || exception instanceof ExternalTransportException
            || exception instanceof ExternalHttpException httpException && httpException.isRetryable();
    }

    /**
     * 判断可重试结果是否成立。
     *
     * @param status 状态
     * @param error 触发本次处理的异常或失败原因
     * @return 可重试结果是否成立
     */
    private static boolean isRetryableResult(int status, Exception error) {
        if (error != null && containsCause(error, ExternalResponseTooLargeException.class)) {
            return false;
        }
        if (status == 429 || status >= 500 && status < 600) {
            return true;
        }
        // 本地磁盘错误、参数错误和响应超限都不会因重发请求而恢复。
        return status == -1 && (error instanceof ResourceAccessException || error instanceof ExternalTimeoutException
            || error instanceof ExternalTransportException);
    }

    /**
     * 计算或读取状态码。
     *
     * @param exception 触发本次处理的异常或失败原因
     * @return 状态码
     */
    private static int statusCode(RuntimeException exception) {
        return exception instanceof ExternalHttpException httpException ? httpException.getStatusCode() : -1;
    }

    /**
     * 检查是否包含原因。
     *
     * @param throwable 触发本次处理的异常或失败原因
     * @param causeType 原因类型
     * @return 检查通过时返回 true
     */
    private static boolean containsCause(Throwable throwable, Class<? extends Throwable> causeType) {
        Throwable current = throwable;
        while (ObjUtil.isNotNull(current)) {
            if (causeType.isInstance(current)) {
                return true;
            }
            current = current.getCause();
        }
        return false;
    }

    /**
     * 计算或读取耗时（纳秒）。
     *
     * @param startedAt 开始时刻时间
     * @return 截至当前的耗时（纳秒）
     */
    private static long elapsedNanos(long startedAt) {
        return Math.max(0L, System.nanoTime() - startedAt);
    }

    /**
     * {@code statusCode == -1} 表示没有收到 HTTP 响应。
     *
     * @param statusCode HTTP 状态码；未收到响应时为 -1
     * @param body 响应正文
     * @param error 请求过程中捕获的异常
     */
    public record HttpResult(int statusCode, String body, HttpHeaders headers, Exception error) {

        /** 单次调用由调度方决定下次访问时间，缺少有效 Retry-After 时返回 null。 */
        public Duration retryAfter(Instant now) {
            return HttpClient.retryAfter(headers, now);
        }

        /**
         * 初始化HTTP结果持有的状态与依赖。
         *
         * @param statusCode 状态码
         * @param body 正文
         * @param error 触发本次处理的异常或失败原因
         */
        public HttpResult(int statusCode, String body, Exception error) {
            this(statusCode, body, HttpHeaders.EMPTY, error);
        }

        /**
         * 初始化HTTP结果持有的状态与依赖。
         *
         * @param statusCode 状态码
         * @param body 正文
         * @param headers 标头
         * @param error 触发本次处理的异常或失败原因
         */
        public HttpResult {
            headers = immutableHeaders(headers);
        }

        /**
         * 判断成功是否成立。
         *
         * @return 成功是否成立
         */
        public boolean isSuccess() {
            return statusCode >= 200 && statusCode < 300;
        }

        /**
         * 判断请求过于频繁是否成立。
         *
         * @return 请求过于频繁是否成立
         */
        public boolean isTooManyRequests() {
            return statusCode == 429;
        }

        /**
         * 判断可重试是否成立。
         *
         * @return 可重试是否成立
         */
        public boolean isRetryable() {
            return isRetryableResult(statusCode, error);
        }

        /**
         * 判断HTTP 状态是否属于 2xx。
         *
         * @return 状态码处于 200 到 299 时返回 true
         */
        public boolean is2xx() {
            return HttpStatusCode.valueOf(statusCode == -1 ? 599 : statusCode).is2xxSuccessful();
        }
    }

    /** 受限二进制 GET 结果。未收到 HTTP 响应时状态为 -1，错误原因保留在 error 中。 */
    public record ByteResult(int statusCode, byte[] body, HttpHeaders headers, Exception error) {

        /**
         * 初始化字节结果持有的状态与依赖。
         *
         * @param statusCode 状态码
         * @param body 正文
         * @param error 触发本次处理的异常或失败原因
         */
        public ByteResult(int statusCode, byte[] body, Exception error) {
            this(statusCode, body, HttpHeaders.EMPTY, error);
        }

        /**
         * 初始化字节结果持有的状态与依赖。
         *
         * @param statusCode 状态码
         * @param body 正文
         * @param headers 标头
         * @param error 触发本次处理的异常或失败原因
         */
        public ByteResult {
            headers = immutableHeaders(headers);
        }

        /**
         * 判断成功是否成立。
         *
         * @return 成功是否成立
         */
        public boolean isSuccess() {
            return statusCode >= 200 && statusCode < 300;
        }

        /**
         * 判断可重试是否成立。
         *
         * @return 可重试是否成立
         */
        public boolean isRetryable() {
            return isRetryableResult(statusCode, error);
        }
    }

    /** 受限文本 GET 结果。bytes 记录下载的字节数，与解码后的字符数无关。 */
    public record TextResult(int statusCode, String body, HttpHeaders headers, long bytes, Exception error) {

        /**
         * 初始化文本结果持有的状态与依赖。
         *
         * @param statusCode 状态码
         * @param body 正文
         * @param error 触发本次处理的异常或失败原因
         */
        public TextResult(int statusCode, String body, Exception error) {
            this(statusCode, body, HttpHeaders.EMPTY, 0, error);
        }

        /**
         * 初始化文本结果持有的状态与依赖。
         *
         * @param statusCode 状态码
         * @param body 正文
         * @param headers 标头
         * @param bytes 字节
         * @param error 触发本次处理的异常或失败原因
         */
        public TextResult {
            headers = immutableHeaders(headers);
        }

        /**
         * 判断成功是否成立。
         *
         * @return 成功是否成立
         */
        public boolean isSuccess() {
            return statusCode >= 200 && statusCode < 300;
        }

        /**
         * 判断可重试是否成立。
         *
         * @return 可重试是否成立
         */
        public boolean isRetryable() {
            return isRetryableResult(statusCode, error);
        }
    }

    /** 文件下载结果。成功时 bytes 为写入目标文件的实际字节数。 */
    public record DownloadResult(int statusCode, long bytes, HttpHeaders headers, Exception error) {

        /**
         * 初始化下载结果持有的状态与依赖。
         *
         * @param statusCode 状态码
         * @param bytes 字节
         * @param error 触发本次处理的异常或失败原因
         */
        public DownloadResult(int statusCode, long bytes, Exception error) {
            this(statusCode, bytes, HttpHeaders.EMPTY, error);
        }

        /**
         * 初始化下载结果持有的状态与依赖。
         *
         * @param statusCode 状态码
         * @param bytes 字节
         * @param headers 标头
         * @param error 触发本次处理的异常或失败原因
         */
        public DownloadResult {
            headers = immutableHeaders(headers);
        }

        /**
         * 判断成功是否成立。
         *
         * @return 成功是否成立
         */
        public boolean isSuccess() {
            return statusCode >= 200 && statusCode < 300;
        }

        /**
         * 判断可重试是否成立。
         *
         * @return 可重试是否成立
         */
        public boolean isRetryable() {
            return isRetryableResult(statusCode, error);
        }
    }
}
