package com.nnm.bot.core.plugin.api;

import com.nnm.bot.core.plugin.constant.CommandExecutionConstants.CommandErrorCode;
import com.nnm.bot.common.error.SystemException;
import cn.hutool.core.text.CharSequenceUtil;

import java.util.Objects;

/**
 * 数据库命令定义在核心层的只读投影。
 *
 * @param code 稳定命令编码
 * @param name 命令显示名称
 * @param gameCode 所属功能域编码
 * @param description 命令说明
 * @param preferredTrigger 已指定的入口，未指定时使用命令名称
 * @param configuration 命令运行配置
 */
public record CommandDefinitionDTO(String code, String name, String gameCode, String description,
    String preferredTrigger, CommandExecutionConfigurationDTO configuration) {

    /**
     * 构造命令定义DTO，校验其输入约束。
     *
     * @param code 协议或业务定义中的编码
     * @param name 用于查找或展示的名称
     * @param gameCode 游戏编码
     * @param description 说明
     * @param preferredTrigger 已指定的入口，未指定时使用命令名称
     * @param configuration 配置
     */
    public CommandDefinitionDTO {
        code = requireText(code, "code");
        name = requireText(name, "name");
        gameCode = requireText(gameCode, "gameCode");
        description = CharSequenceUtil.trim(Objects.requireNonNullElse(description, ""));
        configuration = Objects.requireNonNull(configuration, "configuration must not be null");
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
