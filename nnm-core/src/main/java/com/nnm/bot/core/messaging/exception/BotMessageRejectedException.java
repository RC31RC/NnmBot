package com.nnm.bot.core.messaging.exception;

import com.nnm.bot.common.error.SystemException;
import com.nnm.bot.core.channel.constant.BotChannelErrorCode;

/** 只用于协议明确确认未接受的请求；缺失回执、超时和断线不能使用此类型。 */
public class BotMessageRejectedException extends SystemException {
    /** @param message 渠道诊断信息 */
    public BotMessageRejectedException(String message) {
        super(BotChannelErrorCode.MESSAGE_SEND_FAILED, message);
    }
}
