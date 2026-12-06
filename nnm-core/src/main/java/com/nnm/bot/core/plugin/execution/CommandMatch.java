package com.nnm.bot.core.plugin.execution;

import com.nnm.bot.core.plugin.api.CommandInvocation;
import com.nnm.bot.core.plugin.registry.RuntimeCommand;
import java.util.Objects;

/**
 * 单次消息匹配结果。
 *
 * @param command 匹配到的运行时命令
 * @param invocation 传给插件的调用参数
 */
public record CommandMatch(RuntimeCommand command, CommandInvocation invocation) {

    /**
     * 初始化命令匹配结果持有的状态与依赖。
     *
     * @param command 命令
     * @param invocation 已经匹配的命令及其触发消息上下文
     */
    public CommandMatch {
        command = Objects.requireNonNull(command, "command must not be null");
        invocation = Objects.requireNonNull(invocation, "invocation must not be null");
    }
}
