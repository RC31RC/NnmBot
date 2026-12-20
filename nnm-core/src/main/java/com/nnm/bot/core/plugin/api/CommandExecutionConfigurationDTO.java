package com.nnm.bot.core.plugin.api;

import cn.hutool.core.text.CharSequenceUtil;

import cn.hutool.core.collection.CollUtil;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;

/** 数据库命令配置在核心层的只读投影。 */
public record CommandExecutionConfigurationDTO(boolean enabled, List<CommandTrigger> triggers,
    String permissionOverride, long cooldownSeconds, boolean mentionInvoker, boolean leadingArgumentsEnabled,
    CommandPolicyDTO policy) {

    /**
     * 构造命令执行配置DTO，校验其输入约束。
     *
     * @param enabled 启用
     * @param triggers 触发词集合
     * @param permissionOverride 权限覆盖
     * @param cooldownSeconds 冷却秒数
     * @param mentionInvoker 提及{@code Invoker}
     * @param leadingArgumentsEnabled 是否允许插件校验触发词前的参数
     * @param policy 策略
     */
    public CommandExecutionConfigurationDTO {
        triggers = immutableTriggers(triggers);
        permissionOverride = CharSequenceUtil.trim(CharSequenceUtil.blankToDefault(permissionOverride, ""));
        cooldownSeconds = Math.max(0, cooldownSeconds);
        Objects.requireNonNull(policy, "命令策略不能为空");
    }

    /**
     * 创建采用默认值的命令执行配置DTO。
     *
     * @return 命令执行配置
     */
    public static CommandExecutionConfigurationDTO defaults() {
        return new CommandExecutionConfigurationDTO(true, List.of(), "", 0, false, false,
            CommandPolicyDTO.UNCONFIGURED);
    }

    /**
     * 返回停用时的默认配置。
     *
     * @return 命令执行配置
     */
    public static CommandExecutionConfigurationDTO disabledDefaults() {
        return new CommandExecutionConfigurationDTO(false, List.of(), "", 0, false, false,
            CommandPolicyDTO.UNCONFIGURED);
    }

    /**
     * 返回符合当前条件的不可变触发词集合。
     *
     * @param source 来源
     * @return 匹配到的命令触发词列表
     */
    private static List<CommandTrigger> immutableTriggers(List<CommandTrigger> source) {
        if (CollUtil.isEmpty(source))
            return List.of();
        Map<String, CommandTrigger> unique = new LinkedHashMap<>();
        for (CommandTrigger trigger : source) {
            if (trigger != null)
                unique.putIfAbsent(trigger.name().toLowerCase(Locale.ROOT), trigger);
        }
        return List.copyOf(unique.values());
    }
}
