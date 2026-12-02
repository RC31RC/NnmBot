package com.nnm.bot.core.plugin.response.receipt;

import com.nnm.bot.core.channel.constant.BotPlatform;

/** 渠道已尝试发送且平台回执未知时的处理入口。 */
public interface UnknownDeliveryHandler {

    /** @return 该处理器负责的实际发送渠道 */
    BotPlatform platform();

    /**
     * 在资源清理后接收一次未知结果。
     *
     * @param delivery 未知结果的定位信息和原始异常
     */
    void handle(UnknownDeliveryDTO delivery);
}
