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

    /** 每分钟检查是否需要从上游拉取；成功刷新间隔由 Service 门控。 */
    @Scheduled(initialDelayString = "1m", fixedDelayString = "1m")
    public void refreshArbitrationSchedule() {
        warframeArbitrationRefreshService.refresh();
    }
}
