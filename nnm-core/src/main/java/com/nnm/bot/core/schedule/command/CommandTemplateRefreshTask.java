package com.nnm.bot.core.schedule.command;

import com.nnm.bot.core.plugin.response.CommandTemplateCache;
import jakarta.annotation.Resource;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** 每个实例独立补偿可能错过的模板变更通知。 */
@Component
public class CommandTemplateRefreshTask {
    /** 启动时已完成初次装载的本地快照。 */
    @Resource
    private CommandTemplateCache commandTemplateCache;

    /** 完成后再等待一个周期，错误交给调度器记录。 */
    @Scheduled(scheduler = "refreshScheduler", initialDelayString = "20m", fixedDelayString = "20m")
    public void refresh() {
        commandTemplateCache.refresh();
    }
}
