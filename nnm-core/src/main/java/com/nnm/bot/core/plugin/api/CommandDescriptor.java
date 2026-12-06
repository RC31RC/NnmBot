package com.nnm.bot.core.plugin.api;

import com.nnm.bot.core.plugin.constant.CommandExecutionConstants.CommandErrorCode;
import com.nnm.bot.common.error.SystemException;
import cn.hutool.core.text.CharSequenceUtil;
import cn.hutool.core.collection.CollUtil;

import com.nnm.bot.core.plugin.constant.CommandBoundaryPolicy;
import com.nnm.bot.core.plugin.constant.MatchType;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;

/**
 * 用于注册和展示机器人命令的不可变元数据。
 *
 * @param code 用于配置和权限校验的稳定命令编码
 * @param name 命令主名称
 * @param triggers 额外的命令触发词
 * @param description 帮助菜单中的说明
 * @param permission 可选的权限码
 * @param matchType 命令查找策略
 * @param order 展示顺序和回退匹配顺序
 */
public record CommandDescriptor(String code, String name, List<CommandTrigger> triggers, String description,
    String permission, MatchType matchType, int order) {

    /**
     * 初始化命令描述符持有的状态与依赖。
     *
     * @param code 协议或业务定义中的编码
     * @param name 用于查找或展示的名称
     * @param triggers 触发词集合
     * @param description 说明
     * @param permission 权限
     * @param matchType 匹配结果类型
     * @param order 订单
     */
    public CommandDescriptor {
        code = requireText(code, "code");
        name = requireText(name, "name");
        description = Objects.requireNonNullElse(description, "");
        permission = Objects.requireNonNullElse(permission, "");
        matchType = Objects.requireNonNull(matchType, "matchType must not be null");
        triggers = immutableTriggers(triggers);
    }

    /**
     * 查找触发词集合。
     *
     * @return 匹配到的命令触发词列表
     */
    public List<CommandTrigger> lookupTriggers() {
        Map<String, CommandTrigger> lookup = new LinkedHashMap<>();
        for (CommandTrigger trigger : triggers) {
            lookup.put(trigger.name().toLowerCase(Locale.ROOT), trigger);
        }
        lookup.putIfAbsent(name.toLowerCase(Locale.ROOT),
            new CommandTrigger(name, CommandBoundaryPolicy.defaultFor(name)));
        return List.copyOf(lookup.values());
    }

    /**
     * 返回符合当前条件的不可变触发词集合。
     *
     * @param triggers 触发词集合
     * @return 匹配到的命令触发词列表
     */
    private static List<CommandTrigger> immutableTriggers(List<CommandTrigger> triggers) {
        if (CollUtil.isEmpty(triggers)) {
            return List.of();
        }
        Map<String, CommandTrigger> normalized = new LinkedHashMap<>();
        for (CommandTrigger trigger : triggers) {
            CommandTrigger commandTrigger = Objects.requireNonNull(trigger, "trigger must not be null");
            normalized.putIfAbsent(commandTrigger.name().toLowerCase(Locale.ROOT), commandTrigger);
        }
        return List.copyOf(normalized.values());
    }

    /**
     * 校验必需的文本。
     *
     * @param value 接受本次校验或规范化的值
     * @param field 字段
     * @return 必需文本文本
     */
    private static String requireText(String value, String field) {
        String normalized = CharSequenceUtil.trim(Objects.requireNonNull(value, field + " must not be null"));
        if (CharSequenceUtil.isEmpty(normalized)) {
            throw new SystemException(CommandErrorCode.COMMAND_CONFIGURATION_INVALID, field + " must not be blank");
        }
        return normalized;
    }
}
