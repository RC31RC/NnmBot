package com.nnm.bot.core.qqofficial.api;

import com.nnm.bot.common.error.BusinessException;
import com.nnm.bot.common.error.ErrorCode;
import com.nnm.bot.qqsdk.api.QqOfficialException;
import com.nnm.bot.qqsdk.constant.QqOfficialErrorCode;
import org.springframework.http.HttpStatus;

/** 将 SDK 的稳定错误映射到应用的命令和管理 API 错误契约。 */
public final class QqOfficialBusinessException extends BusinessException {
    public QqOfficialBusinessException(QqOfficialErrorCode error) {
        super(new AppError(error));
    }

    public QqOfficialBusinessException(QqOfficialErrorCode error, Throwable cause) {
        super(new AppError(error), cause);
    }

    public QqOfficialBusinessException(QqOfficialException failure) {
        this(failure.error(), failure);
    }

    private record AppError(QqOfficialErrorCode error) implements ErrorCode {
        @Override
        public int getCode() {
            return error.getCode();
        }

        @Override
        public String getMessage() {
            return error.getMessage();
        }

        @Override
        public HttpStatus getStatus() {
            return HttpStatus.valueOf(error.getStatus());
        }
    }
}
