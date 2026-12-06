package com.nnm.bot.admin.schedule.channel;

import com.nnm.bot.admin.service.bot.channel.impl.BotChannelStatusBroadcaster;
import jakarta.annotation.Resource;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** 触发本实例的状态采集与 SSE 心跳。 */
@Component
public class BotChannelStatusRefreshTask {
    /** 采集共享状态并分派本地 SSE 更新。 */
    @Resource
    private BotChannelStatusBroadcaster botChannelStatusBroadcaster;

    /** 定期采集机器人状态，首屏状态由订阅建立时读取。 */
    @Scheduled(initialDelayString = "2s", fixedDelayString = "2s")
    public void refreshBotChannelStatus() {
        botChannelStatusBroadcaster.refresh();
    }

    /** 向本实例的 SSE 订阅发送保活事件。 */
    @Scheduled(initialDelayString = "25s", fixedDelayString = "25s")
    public void sendBotChannelStatusHeartbeat() {
        botChannelStatusBroadcaster.heartbeat();
    }
}
