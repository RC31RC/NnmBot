package com.nnm.bot.core.messaging.model;

/** 渠道为入站事件声明是否只在当前协议中投递。 */
public interface BotInboundSource {
    /** @return 平台自身产生的交互事件，不会被其他群聊渠道重复接收。 */
    boolean channelOnly();
}
