package com.nnm.bot.admin.schedule.channel;

import com.nnm.bot.admin.service.bot.channel.impl.BotChannelStatusBroadcaster;
import com.nnm.bot.core.config.BotCacheProperties;
import jakarta.annotation.Resource;
import org.springframework.scheduling.annotation.SchedulingConfigurer;
import org.springframework.scheduling.config.ScheduledTaskRegistrar;
import org.springframework.stereotype.Component;

/** 触发本实例的状态采集与 SSE 心跳。 */
@Component
public class BotChannelStatusRefreshTask implements SchedulingConfigurer {
    /** 采集共享状态并分派本地 SSE 更新。 */
    @Resource
    private BotChannelStatusBroadcaster broadcaster;
    /** 状态采集周期和心跳间隔。 */
    @Resource
    private BotCacheProperties properties;

    @Override
    public void configureTasks(ScheduledTaskRegistrar tasks) {
        tasks.addFixedDelayTask(broadcaster::refresh, properties.statusRefresh());
        tasks.addFixedDelayTask(broadcaster::heartbeat, properties.statusHeartbeat());
    }
}
