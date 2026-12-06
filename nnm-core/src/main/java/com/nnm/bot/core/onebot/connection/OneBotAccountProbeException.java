package com.nnm.bot.core.onebot.connection;

import com.nnm.bot.common.error.SystemException;
import com.nnm.bot.core.channel.constant.BotChannelErrorCode;

/** OneBot 账号探测失败，包含连接、超时或协议响应错误。 */
public class OneBotAccountProbeException extends SystemException {

    /**
     * 构造OneBot账号探测异常，保留错误定位所需的信息。
     *
     * @param message 消息
     */
    public OneBotAccountProbeException(String message) {
        super(BotChannelErrorCode.INSTANCE_START_FAILED, message);
    }

    /**
     * 构造OneBot账号探测异常，保留错误定位所需的信息。
     *
     * @param message 消息
     * @param cause 提供底层诊断的原始异常
     */
    public OneBotAccountProbeException(String message, Throwable cause) {
        super(BotChannelErrorCode.INSTANCE_START_FAILED, message, cause);
    }
}
