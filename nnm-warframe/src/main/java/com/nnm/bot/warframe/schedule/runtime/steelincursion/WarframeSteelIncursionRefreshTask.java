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

    /** 每分钟检查是否需要从上游拉取；成功刷新间隔由 Service 门控。 */
    @Scheduled(initialDelayString = "1m", fixedDelayString = "1m")
    public void refreshSteelIncursionSchedule() {
        warframeSteelIncursionRefreshService.refresh();
    }
}
