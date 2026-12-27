package com.nnm.bot.core.messaging.exception;

/** 平台明确拒绝了本次消息创建，且原因是回复窗口、次数或发送频率限制。 */
public final class BotMessageQuotaExceededException extends BotMessageRejectedException {
    /** 仅在能确认本条消息未被接受时构造，保留协议响应供诊断。 */
    public BotMessageQuotaExceededException(Throwable cause) {
        super("当前渠道回复额度不足或窗口已结束", cause);
    }
}
