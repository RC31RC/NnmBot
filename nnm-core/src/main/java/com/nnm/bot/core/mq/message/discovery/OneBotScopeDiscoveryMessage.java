package com.nnm.bot.core.mq.message.discovery;

import com.nnm.bot.core.mq.messagedescriptor.discovery.OneBotScopeDiscoveryMessageDescriptor;

/** 跨实例传输消息；发布和消费策略由独立描述符定义。 */
public final class OneBotScopeDiscoveryMessage extends OneBotScopeDiscoveryMessageDescriptor {
    /** 初始化OneBot作用域发现消息持有的状态与依赖。 */
    public OneBotScopeDiscoveryMessage() {}

    /**
     * 初始化OneBot作用域发现消息持有的状态与依赖。
     *
     * @param payload 载荷
     */
    public OneBotScopeDiscoveryMessage(OneBotScopeDiscoveryDTO payload) {
        super(payload);
    }
}
