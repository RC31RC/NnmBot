package com.nnm.bot.warframe.schedule.runtime.kuva;

import com.nnm.bot.warframe.runtime.service.kuva.WarframeKuvaMissionService;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Component;

/** 赤毒独立刷新入口，自动轮询已暂停。 */
@Component
public class KuvaMissionPollingTask {
    @Resource
    private WarframeKuvaMissionService warframeKuvaMissionService;

    /** 按独立配置刷新赤毒任务内存快照。 */
    public void execute() {
        warframeKuvaMissionService.refresh();
    }
}
