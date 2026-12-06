package com.nnm.bot.core.schedule.channel;

import com.nnm.bot.core.channel.topology.BotTopologyStore;
import jakarta.annotation.Resource;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** 仅负责本实例周期触发；状态与生命周期仍由所属组件维护。 */
@Component
public class BotTopologyRefreshTask {
    @Resource
    private BotTopologyStore botTopologyStore;

    /** 从配置库刷新本实例的机器人拓扑快照。 */
    @Scheduled(initialDelayString = "60s", fixedDelayString = "60s")
    public void refreshBotTopology() {
        botTopologyStore.refresh();
    }
}
