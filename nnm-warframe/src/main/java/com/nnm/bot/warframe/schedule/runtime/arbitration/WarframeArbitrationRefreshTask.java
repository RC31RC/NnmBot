package com.nnm.bot.warframe.schedule.runtime.arbitration;

import com.nnm.bot.warframe.runtime.service.arbitration.WarframeArbitrationRefreshService;
import jakarta.annotation.Resource;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** 独立拉取 browse.wf 仲裁排期。 */
@Component
public class WarframeArbitrationRefreshTask {
    @Resource
    private WarframeArbitrationRefreshService warframeArbitrationRefreshService;

    /** 启动采集之后每十天更新一次本实例的仲裁排期。 */
    @Scheduled(scheduler = "refreshScheduler", initialDelayString = "0s", fixedDelayString = "10d")
    public void refreshArbitrationSchedule() {
        warframeArbitrationRefreshService.refresh();
    }
}
