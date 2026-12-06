package com.nnm.bot.core.qqofficial.api;

import com.nnm.bot.common.error.BusinessException;
import com.nnm.bot.common.error.ErrorCode;
import com.nnm.bot.qqsdk.api.QqOfficialException;
import com.nnm.bot.qqsdk.constant.QqOfficialErrorCode;
import org.springframework.http.HttpStatus;

/** 将 SDK 的稳定错误映射到应用的命令和管理 API 错误契约。 */
public final class QqOfficialBusinessException extends BusinessException {
    /**
     * 构造QQ 官方业务异常，保留错误定位所需的信息。
     *
     * @param error 触发本次处理的异常或失败原因
     */
    public QqOfficialBusinessException(QqOfficialErrorCode error) {
        super(new AppError(error));
    }

    /**
     * 构造QQ 官方业务异常，保留错误定位所需的信息。
     *
     * @param error 触发本次处理的异常或失败原因
     * @param cause 提供底层诊断的原始异常
     */
    public QqOfficialBusinessException(QqOfficialErrorCode error, Throwable cause) {
        super(new AppError(error), cause);
    }

    /**
     * 构造QQ 官方业务异常，保留错误定位所需的信息。
     *
     * @param failure 触发本次处理的异常或失败原因
     */
    public QqOfficialBusinessException(QqOfficialException failure) {
        this(failure.error(), failure);
    }

    private record AppError(QqOfficialErrorCode error) implements ErrorCode {
        /**
         * 获取编码。
         *
         * @return 编码
         */
        @Override
        public int getCode() {
            return error.getCode();
        }

        /**
         * 获取消息。
         *
         * @return 消息文本
         */
        @Override
        public String getMessage() {
            return error.getMessage();
        }

        /**
         * 获取状态。
         *
         * @return HTTP状态
         */
        @Override
        public HttpStatus getStatus() {
            return HttpStatus.valueOf(error.getStatus());
        }
    }
}
