package com.nnm.bot.warframe.schedule.runtime.riven;

import com.nnm.bot.warframe.runtime.service.riven.WarframeRivenWeeklyService;
import jakarta.annotation.Resource;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** 在每个实例中刷新外部紫卡周统计快照。 */
@Component
public class WarframeRivenWeeklyRefreshTask {
    /** 采集并更新本实例读取的周统计。 */
    @Resource
    private WarframeRivenWeeklyService warframeRivenWeeklyService;

    /** 在北京时间周一傍晚采集本周发布的成交资料。 */
    @Scheduled(scheduler = "refreshScheduler", initialDelayString = "0s")
    @Scheduled(scheduler = "refreshScheduler", cron = "0 5 18 * * MON", zone = "Asia/Shanghai")
    public void refreshRivenWeeklySnapshot() {
        warframeRivenWeeklyService.refresh();
    }
}
