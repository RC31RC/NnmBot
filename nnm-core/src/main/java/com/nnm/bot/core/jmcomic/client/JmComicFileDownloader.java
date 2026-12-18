package com.nnm.bot.core.jmcomic.client;

import com.nnm.bot.common.digest.Sha256;
import com.nnm.bot.common.error.BusinessException;
import com.nnm.bot.core.jmcomic.config.JmComicProperties;
import com.nnm.bot.core.jmcomic.constant.JmComicErrorCode;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.Resource;
import java.io.EOFException;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.SocketException;
import java.net.SocketTimeoutException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.concurrent.atomic.AtomicLong;
import okhttp3.HttpUrl;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;
import org.springframework.stereotype.Component;

/** 流式下载整包和阅读图片。所有传输共享同一任务的字节预算。 */
@Component
public class JmComicFileDownloader {
    private static final int BUFFER_BYTES = 64 * 1024;

    /** 复用协议客户端的代理、连接池和登录态。 */
    @Resource
    private JmComicClient jmComicClient;

    /** 单页传输重试上限。 */
    @Resource
    private JmComicProperties jmComicProperties;

    private OkHttpClient archiveHttp;
    private OkHttpClient pageHttp;

    /** 初始化JM归档下载器的运行状态与依赖资源。 */
    @PostConstruct
    void initialize() {
        archiveHttp = jmComicClient.archiveHttp();
        pageHttp = jmComicClient.pageHttp();
    }

    /**
     * 下载章节文件并计算摘要，用于发现上游为不同章节返回同一整包。
     *
     * @param url 上游签发的整包地址
     * @param target 本章独占的临时文件
     * @param budget 当前作品所有章节共享的下载预算
     * @return 已落盘文件的 SHA-256
     * @throws IOException 上游响应异常、传输不完整或落盘失败
     */
    public String downloadArchive(HttpUrl url, Path target, Budget budget) throws IOException {
        Request request = new Request.Builder().url(url).build();
        try (Response response = archiveHttp.newCall(request).execute()) {
            if (response.code() == HttpURLConnection.HTTP_FORBIDDEN) {
                throw new BusinessException(JmComicErrorCode.ARCHIVE_ACCESS_DENIED);
            }
            if (response.code() != HttpURLConnection.HTTP_OK) {
                JmComicErrorCode error = JmComicErrorCode.ARCHIVE_HTTP_FAILED;
                throw new BusinessException(error, error.getMessage().formatted(response.code()));
            }
            MessageDigest digest = Sha256.newDigest();
            store(response.body(), target, budget, digest);
            return HexFormat.of().formatHex(digest.digest());
        }
    }

    /** 仅重试发生中断或临时服务错误的单页。每次从头覆盖私有临时文件，已读字节不退回。 */
    public void downloadPage(HttpUrl url, Path target, Budget budget) throws IOException {
        Request request = new Request.Builder().url(url).build();
        for (int attempt = 1; ; attempt++) {
            try (Response response = pageHttp.newCall(request).execute()) {
                int code = response.code();
                if (code == HttpURLConnection.HTTP_OK) {
                    store(response.body(), target, budget, null);
                    return;
                }
                if (attempt >= jmComicProperties.getPageAttempts() || (code != HttpURLConnection.HTTP_BAD_GATEWAY
                    && code != HttpURLConnection.HTTP_UNAVAILABLE && code != HttpURLConnection.HTTP_GATEWAY_TIMEOUT)
                    || response.header("Retry-After") != null) {
                    throw new IOException("JM image HTTP " + code);
                }
            } catch (SocketTimeoutException | SocketException | EOFException failure) {
                if (attempt >= jmComicProperties.getPageAttempts() || Thread.currentThread().isInterrupted()) {
                    throw failure;
                }
            }
        }
    }

    /** 流式落盘，整包额外计算摘要用于跨章查重。 */
    private static void store(ResponseBody responseBody, Path target, Budget budget, MessageDigest digest)
        throws IOException {
        if (responseBody == null) {
            throw new IOException("JM archive response body is missing");
        }
        long expected = responseBody.contentLength();
        budget.check(expected);
        long copied = 0;
        try (InputStream inputStream = responseBody.byteStream();
            OutputStream outputStream = Files.newOutputStream(target)) {
            byte[] buffer = new byte[BUFFER_BYTES];
            int count;
            while ((count = inputStream.read(buffer)) != -1) {
                budget.consume(count);
                outputStream.write(buffer, 0, count);
                if (digest != null) {
                    digest.update(buffer, 0, count);
                }
                copied += count;
            }
        }
        if (copied == 0 || (expected >= 0 && expected != copied)) {
            throw new EOFException("JM response length was incomplete");
        }
    }

    /** 在章节线程间原子扣减实际读取的字节，发送端未声明长度时仍然有上限。 */
    public static final class Budget {
        private final long limit;
        private final AtomicLong remaining;

        /**
         * 初始化JM归档下载器预算持有的状态与依赖。
         *
         * @param limit 最多处理的条目数
         */
        public Budget(long limit) {
            this.limit = limit;
            this.remaining = new AtomicLong(limit);
        }

        /**
         * 处理检查相关状态。
         *
         * @param length 待处理数据的长度
         */
        private void check(long length) {
            if (length > remaining.get()) {
                throw tooLarge();
            }
        }

        /**
         * 接收JM归档下载器预算事件并交给对应的业务处理。
         *
         * @param count 数量
         */
        private void consume(int count) {
            if (remaining.addAndGet(-count) < 0) {
                throw tooLarge();
            }
        }

        /**
         * 返回超过限制过大。
         *
         * @return 业务异常
         */
        private BusinessException tooLarge() {
            JmComicErrorCode error = JmComicErrorCode.WHOLE_STREAM_SIZE_LIMIT;
            return new BusinessException(error, error.getMessage().formatted(limit));
        }
    }
}
