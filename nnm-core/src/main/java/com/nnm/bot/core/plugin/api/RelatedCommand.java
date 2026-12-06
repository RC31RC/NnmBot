package com.nnm.bot.core.plugin.api;

import cn.hutool.core.text.CharSequenceUtil;
import com.nnm.bot.common.error.SystemException;
import com.nnm.bot.core.plugin.constant.CommandExecutionConstants.CommandErrorCode;

import com.nnm.bot.core.plugin.constant.CommandPresentationConstants.ParameterType;
import java.util.List;
import java.util.Objects;

/** 源插件声明的可选导航目标；只存稳定命令编码，不持有渠道消息或用户输入模板。 */
public record RelatedCommand(String targetCode, String title, List<Argument> arguments) {
    /**
     * 初始化关联命令持有的状态与依赖。
     *
     * @param targetCode 目标编码
     * @param title 标题
     * @param arguments 参数
     */
    public RelatedCommand {
        if (targetCode == null || !targetCode.matches("[a-zA-Z0-9][a-zA-Z0-9_-]{0,79}") || title == null
            || CharSequenceUtil.isBlank(title) || title.length() > 80)
            throw new SystemException(CommandErrorCode.DELIVERY_PLAN_INVALID, "Invalid related command");
        arguments = List.copyOf(Objects.requireNonNull(arguments, "arguments"));
        if (arguments.size() > 8 || arguments.stream().limit(Math.max(0, arguments.size() - 1))
            .anyMatch(argument -> argument.parameter().type() == ParameterType.TEXT))
            throw new SystemException(CommandErrorCode.DELIVERY_PLAN_INVALID,
                "Only the last related command argument may contain spaces");
    }

    /** 由开发者为关联入参指定校验契约，禁止将未校验的会话文本拼入命令。 */
    public record Argument(RelatedParameter parameter, String value) {
        /**
         * 初始化参数持有的状态与依赖。
         *
         * @param parameter 参数
         * @param value 本次操作接收的值
         */
        public Argument {
            value = Objects.requireNonNull(parameter, "parameter").validate(value);
        }
    }
}
