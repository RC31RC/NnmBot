package com.nnm.bot.common.http;

import com.nnm.bot.common.error.SystemException;
import com.nnm.bot.common.constant.ExternalHttpErrorCode;

/** 外部服务响应超过配置上限时抛出，避免异常响应耗尽应用内存或磁盘。 */
public class ExternalResponseTooLargeException extends SystemException {

    private final String method;
    private final String url;
    private final long maxBytes;

    /**
     * 构造外部响应超过限制过大异常，保留错误定位所需的信息。
     *
     * @param method 方法
     * @param url URL
     * @param maxBytes 允许的最大字节数
     * @param cause 提供底层诊断的原始异常
     */
    public ExternalResponseTooLargeException(String method, String url, long maxBytes, Throwable cause) {
        super(ExternalHttpErrorCode.RESPONSE_TOO_LARGE,
            "External HTTP response is larger than " + maxBytes + " bytes: " + method + " " + url, cause);
        this.method = method;
        this.url = url;
        this.maxBytes = maxBytes;
    }

    /**
     * 读取方法。
     *
     * @return 方法文本
     */
    public String getMethod() {
        return method;
    }

    /**
     * 读取URL。
     *
     * @return 构造或解析后的地址
     */
    public String getUrl() {
        return url;
    }

    /**
     * 读取允许的最大字节数。
     *
     * @return 允许的最大字节数
     */
    public long getMaxBytes() {
        return maxBytes;
    }
}
