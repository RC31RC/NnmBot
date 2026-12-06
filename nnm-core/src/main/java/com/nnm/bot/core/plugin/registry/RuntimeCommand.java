package com.nnm.bot.core.plugin.registry;

import com.nnm.bot.core.plugin.api.CommandDescriptor;
import com.nnm.bot.core.plugin.api.CommandExecutionConfigurationDTO;
import com.nnm.bot.core.plugin.api.BotPlugin;

import java.util.Objects;

/**
 * 插件实现与数据库配置合并后的不可变运行时命令。
 *
 * @param plugin 实际命令处理插件
 * @param descriptor 插件提供的稳定命令描述
 * @param configuration 数据库加载的运行配置
 * @param readOnly 是否在积分事务外执行业务
 */
public record RuntimeCommand(BotPlugin<?> plugin, CommandDescriptor descriptor,
    CommandExecutionConfigurationDTO configuration, boolean readOnly) {

    /**
     * 初始化运行时命令持有的状态与依赖。
     *
     * @param plugin 插件
     * @param descriptor 描述符
     * @param configuration 配置
     * @param readOnly 读取仅
     */
    public RuntimeCommand {
        plugin = Objects.requireNonNull(plugin, "plugin must not be null");
        descriptor = Objects.requireNonNull(descriptor, "descriptor must not be null");
        configuration = Objects.requireNonNull(configuration, "configuration must not be null");
    }
}
