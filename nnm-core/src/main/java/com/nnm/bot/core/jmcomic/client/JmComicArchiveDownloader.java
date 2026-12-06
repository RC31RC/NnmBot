package com.nnm.bot.core.jmcomic.client;

import com.nnm.bot.common.digest.Sha256;
import com.nnm.bot.common.error.BusinessException;
import com.nnm.bot.core.jmcomic.constant.JmComicErrorCode;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.Resource;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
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

/** 流式下载单章整包。并发章节共享作品级字节预算。 */
@Component
public class JmComicArchiveDownloader {
    private static final int BUFFER_BYTES = 64 * 1024;

    /** 复用协议客户端的代理、连接池和登录态。 */
    @Resource
    private JmComicClient jmComicClient;

    private OkHttpClient http;

    /** 初始化JM归档下载器的运行状态与依赖资源。 */
    @PostConstruct
    void initialize() {
        http = jmComicClient.archiveHttp();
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
    public String download(HttpUrl url, Path target, Budget budget) throws IOException {
        Request request = new Request.Builder().url(url).build();
        try (Response response = http.newCall(request).execute()) {
            return store(response, target, budget);
        }
    }

    /**
     * 返回存储。
     *
     * @param response 当前操作使用的响应
     * @param target 目标
     * @param budget 预算
     * @return 存储文本
     * @throws IOException 发生读取、写入或传输错误
     */
    private static String store(Response response, Path target, Budget budget) throws IOException {
        ResponseBody responseBody = response.body();
        if (response.code() != 200 || responseBody == null) {
            throw new IOException("JM archive HTTP " + response.code());
        }
        long expected = responseBody.contentLength();
        budget.check(expected);
        MessageDigest digest = Sha256.newDigest();
        long copied = 0;
        try (InputStream inputStream = responseBody.byteStream();
            OutputStream outputStream = Files.newOutputStream(target)) {
            byte[] buffer = new byte[BUFFER_BYTES];
            int count;
            while ((count = inputStream.read(buffer)) != -1) {
                budget.consume(count);
                outputStream.write(buffer, 0, count);
                digest.update(buffer, 0, count);
                copied += count;
            }
        }
        if (copied == 0 || (expected >= 0 && expected != copied)) {
            throw new IOException("JM archive response length was incomplete");
        }
        return HexFormat.of().formatHex(digest.digest());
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
