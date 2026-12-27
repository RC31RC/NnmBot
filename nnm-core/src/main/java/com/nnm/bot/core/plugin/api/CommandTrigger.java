package com.nnm.bot.core.plugin.api;

import cn.hutool.core.text.CharSequenceUtil;
import com.nnm.bot.common.error.SystemException;
import com.nnm.bot.core.plugin.constant.CommandBoundaryPolicy;
import com.nnm.bot.core.plugin.constant.CommandExecutionConstants.CommandErrorCode;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;

/**
 * 一个可匹配的命令触发词及其参数边界策略。
 */
public record CommandTrigger(String name, CommandBoundaryPolicy boundaryPolicy) {

    /**
     * 管理端冲突校验和运行时注册共用同一组入口。显式别名优先保留自己的边界， 命令名只补缺项，编码仅作内部标识，首选项不会改变匹配顺序。
     */
    public static Map<String, CommandTrigger> index(String name, List<CommandTrigger> aliases) {
        Map<String, CommandTrigger> entries = new LinkedHashMap<>();
        for (CommandTrigger alias : aliases)
            entries.putIfAbsent(alias.name().toLowerCase(Locale.ROOT), alias);
        entries.putIfAbsent(name.toLowerCase(Locale.ROOT), new CommandTrigger(name, null));
        return Collections.unmodifiableMap(entries);
    }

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
