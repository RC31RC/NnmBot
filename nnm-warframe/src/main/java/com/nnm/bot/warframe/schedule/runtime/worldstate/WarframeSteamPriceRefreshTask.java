package com.nnm.bot.warframe.schedule.runtime.worldstate;

import com.nnm.bot.warframe.runtime.service.worldstate.WarframeSteamPriceService;
import jakarta.annotation.Resource;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** 每小时采集本机 Steam 报价，世界状态展示直接查询已发布的目录。 */
@Component
public class WarframeSteamPriceRefreshTask {
    /** 按平台规则校验和更新进程内报价快照。 */
    @Resource
    private WarframeSteamPriceService warframeSteamPriceService;

    /** 刷新一次报价目录。 */
    @Scheduled(scheduler = "refreshScheduler", initialDelayString = "0s", fixedDelayString = "1h")
    public void refresh() {
        warframeSteamPriceService.refresh();
    }
}
