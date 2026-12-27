package com.nnm.bot.core.messaging;

import com.nnm.bot.core.plugin.registry.CommandRegistry;
import jakarta.annotation.Resource;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;

import java.util.Optional;

/** 从本机命令快照读取跨命令提示和主动通知的有效入口，不缓存可变配置。 */
@Component
public class CommandTriggerLookup {
    /** 插件注册完成后才解析目标，避免在构建插件目录时反向初始化注册表。 */
    @Resource
    private ObjectProvider<CommandRegistry> commandRegistryProvider;

    /** 仅返回已启用命令的首选触发词。未指定首选时使用命令名称。 */
    public Optional<String> find(String code) {
        return commandRegistryProvider.getObject().command(code).filter(command -> command.configuration().enabled())
            .map(command -> command.descriptor().preferredTrigger());
    }
}
