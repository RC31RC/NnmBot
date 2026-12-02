package com.nnm.bot.core.schedule.command;

import com.nnm.bot.core.plugin.registry.CommandRegistry;
import jakarta.annotation.Resource;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** 各节点定期校验命令配置，补偿发布或消费失败的通知。 */
@Component
public class CommandRegistryRefreshTask {
    @Resource
    private CommandRegistry registry;

    /** 周期由 nnm.cache.bot.command-refresh 指定，默认 60 秒。 */
    @Scheduled(fixedDelayString = "${nnm.cache.bot.command-refresh:60s}")
    public void execute() {
        registry.refresh();
    }
}
