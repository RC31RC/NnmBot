package com.nnm.bot.core.schedule.channel;

import com.nnm.bot.core.channel.runtime.ClusterBotRuntime;
import jakarta.annotation.Resource;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** 仅负责本实例周期触发；状态与生命周期仍由所属组件维护。 */
@Component
public class BotRuntimeReconciliationTask {
    @Resource
    private ClusterBotRuntime clusterBotRuntime;

    /** 接管当前实例应持有的机器人，并归还已改派的连接。 */
    @Scheduled(scheduler = "lifecycleScheduler", initialDelayString = "10s", fixedDelayString = "10s")
    public void reconcileBotRuntime() {
        clusterBotRuntime.reconcile();
    }
}
