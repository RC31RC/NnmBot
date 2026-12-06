package com.nnm.bot.core.qqofficial.message.outbound;

import com.nnm.bot.core.channel.constant.BotPlatform;
import com.nnm.bot.core.plugin.response.receipt.UnknownDeliveryDTO;
import com.nnm.bot.core.plugin.response.receipt.UnknownDeliveryHandler;
import org.springframework.stereotype.Component;

/** 接收 QQ 官方的未知发送回执，预留协议诊断入口。 */
@Component
public class QqOfficialUnknownDeliveryHandler implements UnknownDeliveryHandler {

    /**
     * 提供该实现适用的机器人渠道平台。
     *
     * @return 该实现适用的机器人渠道平台
     */
    @Override
    public BotPlatform platform() {
        return BotPlatform.QQ_OFFICIAL;
    }

    /**
     * QQ 官方未知投递处理器在此实现中无需执行额外操作。
     *
     * @param delivery 投递
     */
    @Override
    public void handle(UnknownDeliveryDTO delivery) {
        // 供后续解析本渠道原始错误，公共处理由回执服务统一组织。
    }
}
