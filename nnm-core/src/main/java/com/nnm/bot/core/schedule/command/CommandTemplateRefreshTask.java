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

    /** 逐主题串行加载，整轮完成后等待 20 分钟，避免漏刷冷门主题。 */
    @Scheduled(scheduler = "refreshScheduler", initialDelayString = "20m", fixedDelayString = "20m")
    public void refresh() {
        commandTemplateCache.refresh();
    }
}
