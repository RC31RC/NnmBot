package com.nnm.bot.common.http;

import cn.hutool.core.text.CharSequenceUtil;

import com.nnm.bot.common.config.http.HttpClientProperties;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpRequest;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.client.ClientHttpRequestExecution;
import org.springframework.http.client.ClientHttpRequestInterceptor;
import org.springframework.http.client.ClientHttpResponse;

import java.io.FilterInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.Objects;

/** 在转换器读取响应前限制字节数，同时保护普通调用、声明式代理和错误响应。 */
public final class ResponseSizeLimitInterceptor implements ClientHttpRequestInterceptor {

    // 仅为进程内请求属性，不作为 Header 发送给上游。
    static final String STREAMING_DOWNLOAD = ResponseSizeLimitInterceptor.class.getName() + ".download";
    private final HttpClientProperties httpClientProperties;
    private final long maxResponseBodyBytes;

    /**
     * 初始化响应大小上限拦截器持有的状态与依赖。
     *
     * @param httpClientProperties 配置项
     */
    public ResponseSizeLimitInterceptor(HttpClientProperties httpClientProperties) {
        this(httpClientProperties, Long.MAX_VALUE);
    }

    /**
     * 初始化响应大小上限拦截器持有的状态与依赖。
     *
     * @param httpClientProperties 配置项
     * @param maxResponseBodyBytes 最大响应体字节
     */
    public ResponseSizeLimitInterceptor(HttpClientProperties httpClientProperties, long maxResponseBodyBytes) {
        this.httpClientProperties = httpClientProperties;
        if (maxResponseBodyBytes < 1) {
            throw new IllegalArgumentException("maxResponseBodyBytes must be positive");
        }
        this.maxResponseBodyBytes = maxResponseBodyBytes;
    }

    /**
     * 执行 HTTP 请求并用限长响应流保护下游读取。
     *
     * @param httpRequest HTTP请求
     * @param body 正文
     * @param execution 执行
     * @return 客户端HTTP响应
     * @throws IOException 发生读取、写入或传输错误
     */
    @Override
    public ClientHttpResponse intercept(HttpRequest httpRequest, byte[] body, ClientHttpRequestExecution execution)
        throws IOException {
        ClientHttpResponse clientHttpResponse = execution.execute(httpRequest, body);
        return limit(httpRequest, clientHttpResponse);
    }

    /** 限制绕过请求拦截器的流式 PUT 响应。 */
    ClientHttpResponse limit(HttpRequest httpRequest, ClientHttpResponse clientHttpResponse) throws IOException {
        try {
            long limit = Boolean.TRUE.equals(httpRequest.getAttributes().get(STREAMING_DOWNLOAD))
                && clientHttpResponse.getStatusCode().is2xxSuccessful() ? httpClientProperties.getMaxDownloadBytes()
                    : Math.min(maxResponseBodyBytes, httpClientProperties.getMaxResponseBodyBytes());
            // HEAD 的 Content-Length 描述 GET 实体，而非本次响应体，不能据此拒绝。
            String contentEncoding = clientHttpResponse.getHeaders().getFirst(HttpHeaders.CONTENT_ENCODING);
            if (!"HEAD".equals(httpRequest.getMethod().name())
                && (contentEncoding == null || CharSequenceUtil.isBlank(contentEncoding)
                    || "identity".equalsIgnoreCase(CharSequenceUtil.trim(contentEncoding)))
                && clientHttpResponse.getHeaders().getContentLength() > limit) {
                throw tooLarge(httpRequest, limit);
            }
            return new LimitedResponse(clientHttpResponse, httpRequest, limit);
        } catch (IOException | RuntimeException exception) {
            clientHttpResponse.close();
            throw exception;
        }
    }

    /**
     * 返回超过限制过大。
     *
     * @param httpRequest 业务输入中的HTTP请求
     * @param limit 最多处理的条目数
     * @return 外部响应超过限制过大异常
     */
    private static ExternalResponseTooLargeException tooLarge(HttpRequest httpRequest, long limit) {
        return new ExternalResponseTooLargeException(httpRequest.getMethod().name(),
            HttpClient.sanitizeUrl(httpRequest.getURI().toString()), limit, null);
    }

    private static final class LimitedResponse implements ClientHttpResponse {
        private final ClientHttpResponse delegate;
        private final HttpRequest request;
        private final long limit;
        private InputStream input;

        /**
         * 初始化受限的响应持有的状态与依赖。
         *
         * @param delegate {@code delegate}
         * @param httpRequest 业务输入中的HTTP请求
         * @param limit 最多处理的条目数
         */
        private LimitedResponse(ClientHttpResponse delegate, HttpRequest httpRequest, long limit) {
            this.delegate = delegate;
            this.request = httpRequest;
            this.limit = limit;
        }

        /**
         * 返回原始 HTTP 响应的状态码。
         *
         * @return HTTP状态码
         * @throws IOException 发生读取、写入或传输错误
         */
        @Override
        public HttpStatusCode getStatusCode() throws IOException {
            return delegate.getStatusCode();
        }

        /**
         * 返回原始 HTTP 响应的状态文本。
         *
         * @return 状态文本文本
         * @throws IOException 发生读取、写入或传输错误
         */
        @Override
        public String getStatusText() throws IOException {
            return delegate.getStatusText();
        }

        /**
         * 返回原始 HTTP 响应的标头。
         *
         * @return HTTP标头
         */
        @Override
        public HttpHeaders getHeaders() {
            return delegate.getHeaders();
        }

        /**
         * 返回限制累计读取量的包装响应流。
         *
         * @return 供调用方继续使用并关闭的流
         * @throws IOException 发生读取、写入或传输错误
         */
        @Override
        public InputStream getBody() throws IOException {
            if (input == null) {
                input = new FilterInputStream(delegate.getBody()) {
                    private long count;

                    /**
                     * 读取受限的响应。
                     *
                     * @return 读取
                     * @throws IOException 发生读取、写入或传输错误
                     */
                    @Override
                    public int read() throws IOException {
                        int value = in.read();
                        if (value >= 0) {
                            checkSize(1);
                        }
                        return value;
                    }

                    /**
                     * 读取受限的响应。
                     *
                     * @param bytes 字节
                     * @param offset 开始读取的偏移量
                     * @param length 待处理数据的长度
                     * @return 读取
                     * @throws IOException 发生读取、写入或传输错误
                     */
                    @Override
                    public int read(byte[] bytes, int offset, int length) throws IOException {
                        Objects.checkFromIndexSize(offset, length, bytes.length);
                        if (length == 0) {
                            return 0;
                        }
                        // 最多多读一个字节来判定超限，不依赖 Content-Length 的真实性。
                        int allowed = (int)Math.min(length, Math.max(1, limit - count + 1));
                        int read = in.read(bytes, offset, allowed);
                        if (read > 0) {
                            checkSize(read);
                        }
                        return read;
                    }

                    /**
                     * 计算或读取{@code skip}。
                     *
                     * @param amount 数量
                     * @return {@code skip}
                     * @throws IOException 发生读取、写入或传输错误
                     */
                    @Override
                    public long skip(long amount) throws IOException {
                        if (amount <= 0) {
                            return 0;
                        }
                        byte[] buffer = new byte[(int)Math.min(8192, amount)];
                        long skipped = 0;
                        while (skipped < amount) {
                            int read = read(buffer, 0, (int)Math.min(buffer.length, amount - skipped));
                            if (read < 0) {
                                break;
                            }
                            skipped += read;
                        }
                        return skipped;
                    }

                    /**
                     * 检查{@code mark}支持的是否满足条件。
                     *
                     * @return 始终返回 false
                     */
                    @Override
                    public boolean markSupported() {
                        return false;
                    }

                    /**
                     * 受限的响应在此实现中无需执行额外操作。
                     *
                     * @param readLimit 读取上限
                     */
                    @Override
                    public void mark(int readLimit) {
                        // 不允许回退读取位置绕过计数。
                    }

                    /**
                     * 处理{@code reset}相关状态。
                     *
                     * @throws IOException 发生读取、写入或传输错误
                     */
                    @Override
                    public void reset() throws IOException {
                        throw new IOException("Response stream does not support reset");
                    }

                    /**
                     * 校验大小。
                     *
                     * @param read 读取
                     */
                    private void checkSize(int read) {
                        count += read;
                        if (count > limit) {
                            throw tooLarge(request, limit);
                        }
                    }
                };
            }
            return input;
        }

        /** 关闭被包装的响应，释放底层 HTTP 连接。 */
        @Override
        public void close() {
            delegate.close();
        }
    }
}
