package com.nnm.bot.qqsdk.api;

import com.nnm.bot.qqsdk.constant.QqOfficialHttpMethod;
import java.io.IOException;
import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.net.URI;
import java.util.Map;

/** SDK 的 HTTP 传输边界。接入方可复用已有 HTTP 客户端。 */
public interface QqOfficialTransport {
    /**
     * 执行官方 API 调用并解析响应。非成功状态抛出 QQ HTTP 异常。
     *
     * @param method 请求方法
     * @param uri 已编码的请求地址
     * @param headers 请求头
     * @param body JSON 实体，可为空
     * @param responseType 响应类型，无响应体时用 Void
     * @return 解码后的实体
     */
    <T> T request(QqOfficialHttpMethod method, URI uri, Map<String, String> headers, Object body,
        Class<T> responseType);

    /**
     * 上传一次签名素材。调用方持有输入资源，传输不携带 QQ 令牌。
     *
     * @param uri 平台给出的签名地址
     * @param contentType 签名请求的 MIME 类型
     * @param length 请求正文的字节数
     * @param body 请求正文
     * @return 成功响应的 ETag，平台未提供时为空
     */
    String upload(URI uri, String contentType, long length, Body body);

    /** 上传已在内存中的小型素材，返回平台 ETag。 */
    default String uploadBytes(URI uri, String contentType, byte[] bytes) {
        return upload(uri, contentType, bytes.length, () -> new ByteArrayInputStream(bytes));
    }

    /** 可重新打开的上传正文，用于流式发送及关闭资源。 */
    @FunctionalInterface
    interface Body {
        /**
         * 打开输入流。
         *
         * @return 供调用方继续使用并关闭的流
         * @throws IOException 发生读取、写入或传输错误
         */
        InputStream open() throws IOException;
    }
}
