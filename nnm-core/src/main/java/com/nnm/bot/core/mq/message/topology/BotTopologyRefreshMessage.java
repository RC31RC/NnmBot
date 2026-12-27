package com.nnm.bot.core.mq.message.topology;

import com.nnm.bot.core.mq.messagedescriptor.topology.BotTopologyRefreshMessageDescriptor;

/** 跨实例传输消息；发布和消费策略由独立描述符定义。 */
public final class BotTopologyRefreshMessage extends BotTopologyRefreshMessageDescriptor {
    /** 纯模板变更不要求重新查询群组及渠道。 */
    private static final String THEME_PREFIX = "template:";

    /** 只携带主题标识，接收方始终从数据库读当前状态，重复或乱序广播均有效。 */
    public static BotTopologyRefreshMessage forTemplateTheme(long themeId) {
        return new BotTopologyRefreshMessage(THEME_PREFIX + themeId);
    }

    /** 普通拓扑事件返回空，主题事件解析出本次需要刷新的主题。 */
    public Long templateThemeId() {
        String value = payload();
        return value != null && value.startsWith(THEME_PREFIX) ? Long.valueOf(value.substring(THEME_PREFIX.length()))
            : null;
    }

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
