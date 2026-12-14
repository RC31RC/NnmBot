package com.nnm.bot.warframe.schedule.runtime.steelincursion;

import com.nnm.bot.warframe.runtime.service.steelincursion.WarframeSteelIncursionRefreshService;
import jakarta.annotation.Resource;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** 独立拉取 browse.wf 钢铁侵袭排期。 */
@Component
public class WarframeSteelIncursionRefreshTask {
    @Resource
    private WarframeSteelIncursionRefreshService warframeSteelIncursionRefreshService;

    /** 游戏每日 UTC 零点重置，五分钟后采集新一轮侵袭。 */
    @Scheduled(scheduler = "refreshScheduler", initialDelayString = "0s")
    @Scheduled(scheduler = "refreshScheduler", cron = "0 5 0 * * *", zone = "UTC")
    public void refreshSteelIncursionSchedule() {
        warframeSteelIncursionRefreshService.refresh();
    }
}
