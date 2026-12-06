package com.nnm.bot.core.plugin.response;

import com.nnm.bot.common.error.SystemException;
import com.nnm.bot.core.channel.constant.BotChannelErrorCode;

/** 投递故障可能发生在部分消息被接受之后，携带原报告，禁止再补发通用错误回复。 */
public class ReplyDeliveryException extends SystemException {
    private final DeliveryReport report;

    /**
     * 构造回复投递异常，保留错误定位所需的信息。
     *
     * @param report 报告
     * @param cause 提供底层诊断的原始异常
     */
    public ReplyDeliveryException(DeliveryReport report, RuntimeException cause) {
        super(BotChannelErrorCode.MESSAGE_SEND_FAILED, "回复投递失败，不自动重发", cause);
        this.report = report;
    }

    /**
     * 返回报告。
     *
     * @return 投递结果
     */
    public DeliveryReport report() {
        return report;
    }
}
