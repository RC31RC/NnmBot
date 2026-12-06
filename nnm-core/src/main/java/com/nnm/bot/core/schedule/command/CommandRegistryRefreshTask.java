package com.nnm.bot.core.schedule.command;

import com.nnm.bot.core.plugin.registry.CommandRegistry;
import jakarta.annotation.Resource;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** 各节点定期校验命令配置，补偿发布或消费失败的通知。 */
@Component
public class CommandRegistryRefreshTask {
    @Resource
    private CommandRegistry commandRegistry;

    /** 刷新启动时已加载的命令配置，补偿未收到的变更通知。 */
    @Scheduled(initialDelayString = "60s", fixedDelayString = "60s")
    public void refreshCommandRegistry() {
        commandRegistry.refresh();
    }
}
