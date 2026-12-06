package com.nnm.bot.core.plugin.api;

import com.nnm.bot.core.plugin.constant.CommandExecutionConstants.CommandErrorCode;
import com.nnm.bot.common.error.SystemException;
import cn.hutool.core.text.CharSequenceUtil;

import com.nnm.bot.core.plugin.constant.CommandBoundaryPolicy;

import java.util.Objects;

/**
 * 一个可匹配的命令触发词及其参数边界策略。
 */
public record CommandTrigger(String name, CommandBoundaryPolicy boundaryPolicy) {

    /**
     * 初始化命令触发词持有的状态与依赖。
     *
     * @param name 用于查找或展示的名称
     * @param boundaryPolicy 边界策略
     */
    public CommandTrigger {
        name = CharSequenceUtil.trim(Objects.requireNonNull(name, "name must not be null"));
        if (CharSequenceUtil.isEmpty(name)) {
            throw new SystemException(CommandErrorCode.COMMAND_CONFIGURATION_INVALID, "name must not be blank");
        }
        boundaryPolicy = Objects.requireNonNullElse(boundaryPolicy, CommandBoundaryPolicy.defaultFor(name));
    }
}
