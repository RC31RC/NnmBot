package com.nnm.bot.core.plugin.api;

import com.nnm.bot.core.messaging.model.BotMessageContext;

/**
 * 命令执行前置过滤 SPI。核心只定义边界，具体 RBAC 数据由管理模块提供。
 */
public interface CommandAccessPolicy {

    /**
     * 判断当前消息上下文是否具备命令访问权限。
     *
     * @param context 当前消息及调用者身份
     * @param descriptor 命令静态元数据
     * @param configuration 命令运行时配置
     * @return 允许结果或稳定拒绝原因
     */
    CommandAccessDecision check(BotMessageContext context, CommandDescriptor descriptor,
        CommandExecutionConfigurationDTO configuration);
}
