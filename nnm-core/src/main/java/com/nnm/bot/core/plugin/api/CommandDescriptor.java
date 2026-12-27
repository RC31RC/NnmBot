package com.nnm.bot.core.plugin.api;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.text.CharSequenceUtil;
import com.nnm.bot.common.error.SystemException;
import com.nnm.bot.core.plugin.constant.CommandBoundaryPolicy;
import com.nnm.bot.core.plugin.constant.CommandExecutionConstants.CommandErrorCode;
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
 * @param preferredTrigger 生成跨命令操作时使用的有效入口
 */
public record CommandDescriptor(String code, String name, List<CommandTrigger> triggers, String description,
    String permission, MatchType matchType, int order, String preferredTrigger) {

    /**
     * 初始化命令描述符持有的状态与依赖。
     *
     * @param code 协议或业务定义中的编码
     * @param name 用于查找或展示的名称
     * @param triggers 触发词集合
     * @param description 说明
     * @param permission 权限
     * @param matchType 匹配结果类型
     * @param order 展示顺序
     * @param preferredTrigger 管理员选定的入口，可为空
     */
    public CommandDescriptor {
        code = requireText(code, "code");
        name = requireText(name, "name");
        description = Objects.requireNonNullElse(description, "");
        permission = Objects.requireNonNullElse(permission, "");
        matchType = Objects.requireNonNull(matchType, "matchType must not be null");
        triggers = immutableTriggers(triggers);
        // 配置在发布快照时解析一次。手工修改数据库留下的失效首选不能生成无法触发的回发命令。
        String selected = CharSequenceUtil.trim(preferredTrigger);
        if (CharSequenceUtil.isBlank(selected) || name.equalsIgnoreCase(selected))
            preferredTrigger = name;
        else
            preferredTrigger =
                triggers.stream().map(CommandTrigger::name).filter(selected::equalsIgnoreCase).findFirst().orElse(name);
    }

    /** 同命令沿用仍有效的命中词，跨命令及无入站调用的主动提醒使用首选词。 */
    public String replyTrigger(CommandInvocation invocation) {
        if (invocation != null && code.equals(invocation.commandCode()) && (name.equals(invocation.matchedAlias())
            || triggers.stream().anyMatch(trigger -> trigger.name().equals(invocation.matchedAlias()))))
            return invocation.matchedAlias();
        return preferredTrigger();
    }

    /**
     * 查找触发词集合。
     *
     * @return 匹配到的命令触发词列表
     */
    public List<CommandTrigger> lookupTriggers() {
        return List.copyOf(CommandTrigger.index(name, triggers).values());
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
