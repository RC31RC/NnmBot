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
    String permissionOverride, long cooldownSeconds, boolean mentionInvoker, CommandPolicyDTO policy) {

    public CommandExecutionConfigurationDTO {
        triggers = immutableTriggers(triggers);
        permissionOverride = CharSequenceUtil.trim(CharSequenceUtil.blankToDefault(permissionOverride, ""));
        cooldownSeconds = Math.max(0, cooldownSeconds);
        Objects.requireNonNull(policy, "命令策略不能为空");
    }

    public static CommandExecutionConfigurationDTO defaults() {
        return new CommandExecutionConfigurationDTO(true, List.of(), "", 0, false, CommandPolicyDTO.UNCONFIGURED);
    }

    public static CommandExecutionConfigurationDTO disabledDefaults() {
        return new CommandExecutionConfigurationDTO(false, List.of(), "", 0, false, CommandPolicyDTO.UNCONFIGURED);
    }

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
