package com.nnm.bot.core.mq.message.topology;

import com.nnm.bot.core.mq.messagedescriptor.topology.BotTopologyRefreshMessageDescriptor;

/** 跨实例传输消息；发布和消费策略由独立描述符定义。 */
public final class BotTopologyRefreshMessage extends BotTopologyRefreshMessageDescriptor {
    /** 纯模板变更不要求重新查询群组及渠道。 */
    public static final String TEMPLATES = "templates";

    /** 初始化机器人拓扑刷新消息持有的状态与依赖。 */
    public BotTopologyRefreshMessage() {}

    /**
     * 初始化机器人拓扑刷新消息持有的状态与依赖。
     *
     * @param payload 载荷
     */
    public BotTopologyRefreshMessage(String payload) {
        super(payload);
    }
}
