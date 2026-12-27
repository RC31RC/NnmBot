package com.nnm.bot.core.messaging.model;

import com.nnm.bot.core.messaging.constant.BotMessageConstants;
import com.nnm.bot.core.plugin.constant.CommandExecutionConstants.CommandErrorCode;
import com.nnm.bot.common.error.SystemException;
import cn.hutool.core.text.CharSequenceUtil;

import com.nnm.bot.core.plugin.constant.CommandPresentationConstants.ParameterType;
import com.nnm.bot.core.plugin.constant.CommandPresentationConstants.ParameterErrorCode;
import com.nnm.bot.common.error.BusinessException;

/** 关联命令目标插件接受的参数契约。 */
public record RelatedParameter(String name, ParameterType type, int maxLength) {
    /**
     * 初始化关联参数持有的状态与依赖。
     *
     * @param name 用于查找或展示的名称
     * @param type 类型
     * @param maxLength 最大长度
     */
    public RelatedParameter {
        if (name == null || !name.matches("[a-z][a-zA-Z0-9_.]{0,63}") || type == null || maxLength < 1
            || maxLength > BotMessageConstants.MAX_COMMAND_ACTION_LENGTH)
            throw new SystemException(CommandErrorCode.DELIVERY_PLAN_INVALID, "Invalid related parameter contract");
    }

    /** 拒绝多行、不可见控制符和协议提及。只有独立的查询尾串允许引号和转义符。 */
    boolean accepts(String value) {
        if (CharSequenceUtil.isBlank(value) || !value.equals(value.strip()) || value.length() > maxLength
            || value.codePoints()
                .anyMatch(code -> Character.isISOControl(code) || Character.getType(code) == Character.FORMAT)
            || value.contains("[CQ:") || value.contains("<@"))
            return false;
        return switch (type) {
            case TOKEN -> value.matches("[a-zA-Z0-9_./:-]+");
            case POSITIVE_INTEGER -> value.matches("[1-9][0-9]{0,8}");
            case TEXT -> value.indexOf('\\') < 0 && value.indexOf('"') < 0 && value.indexOf('\'') < 0;
            case QUERY -> true;
        };
    }

    /** 声明参数不符合契约时拒绝生成命令。 */
    public String validate(String value) {
        if (!accepts(value))
            throw new BusinessException(ParameterErrorCode.RELATED_PARAMETER_INVALID);
        return value;
    }
}
