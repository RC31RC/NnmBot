package com.nnm.bot.warframe.schedule.runtime.worldstate;

import com.nnm.bot.warframe.runtime.service.worldstate.WarframeWorldStateService;
import jakarta.annotation.Resource;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** 在每个实例中定时刷新本地世界状态快照，失败交由调度框架记录。 */
@Component
public class WorldStatePollingTask {
    @Resource
    private WarframeWorldStateService warframeWorldStateService;

    /**
     * 拉取并发布本实例的最新世界状态；失败直接抛出，保留服务中上次成功的快照。
     */
    @Scheduled(scheduler = "refreshScheduler", initialDelayString = "0s", fixedDelayString = "2m")
    public void refreshWorldState() {
        warframeWorldStateService.refresh();
    }
}
