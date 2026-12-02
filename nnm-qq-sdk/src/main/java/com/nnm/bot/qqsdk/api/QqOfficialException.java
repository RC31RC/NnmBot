package com.nnm.bot.qqsdk.api;

import com.nnm.bot.qqsdk.constant.QqOfficialErrorCode;

/** QQ 协议或传输失败，保留可供接入方映射的错误码。 */
public final class QqOfficialException extends RuntimeException {
    private final QqOfficialErrorCode error;

    public QqOfficialException(QqOfficialErrorCode error) {
        this(error, null);
    }

    public QqOfficialException(QqOfficialErrorCode error, Throwable cause) {
        super(error.getMessage(), cause);
        this.error = error;
    }

    public QqOfficialErrorCode error() {
        return error;
    }
}
