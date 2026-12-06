package com.nnm.bot.core.messaging.exception;

import com.nnm.bot.common.error.SystemException;
import com.nnm.bot.core.channel.constant.BotChannelErrorCode;

/** 仅用于适配器确认创建请求尚未提交的失败，不能用于请求超时或缺失回执。 */
public class BotMessageNotSentException extends SystemException {
    /**
     * 构造机器人消息不{@code Sent}异常，保留错误定位所需的信息。
     *
     * @param message 消息
     */
    public BotMessageNotSentException(String message) {
        super(BotChannelErrorCode.MESSAGE_SEND_FAILED, message);
    }

    /**
     * 构造机器人消息不{@code Sent}异常，保留错误定位所需的信息。
     *
     * @param message 消息
     * @param cause 提供底层诊断的原始异常
     */
    public BotMessageNotSentException(String message, Throwable cause) {
        super(BotChannelErrorCode.MESSAGE_SEND_FAILED, message, cause);
    }
}
