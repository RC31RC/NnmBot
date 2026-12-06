package com.nnm.bot.qqsdk.api;

import com.nnm.bot.qqsdk.constant.QqOfficialErrorCode;

/** QQ 协议或传输失败，保留可供接入方映射的错误码。 */
public final class QqOfficialException extends RuntimeException {
    private final QqOfficialErrorCode error;

    /**
     * 构造QQ 官方异常，保留错误定位所需的信息。
     *
     * @param error 触发本次处理的异常或失败原因
     */
    public QqOfficialException(QqOfficialErrorCode error) {
        this(error, null);
    }

    /**
     * 构造QQ 官方异常，保留错误定位所需的信息。
     *
     * @param error 触发本次处理的异常或失败原因
     * @param cause 提供底层诊断的原始异常
     */
    public QqOfficialException(QqOfficialErrorCode error, Throwable cause) {
        super(error.getMessage(), cause);
        this.error = error;
    }

    /**
     * 返回错误。
     *
     * @return QQ 官方错误码
     */
    public QqOfficialErrorCode error() {
        return error;
    }
}
