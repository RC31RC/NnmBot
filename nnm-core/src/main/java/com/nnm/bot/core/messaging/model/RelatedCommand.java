package com.nnm.bot.core.messaging.model;

import cn.hutool.core.text.CharSequenceUtil;
import com.nnm.bot.common.error.SystemException;
import com.nnm.bot.core.messaging.constant.BotMessageConstants.CommandDisplay;
import com.nnm.bot.core.messaging.constant.BotMessageConstants;
import com.nnm.bot.core.plugin.constant.CommandExecutionConstants.CommandErrorCode;
import com.nnm.bot.core.plugin.constant.CommandPresentationConstants.ParameterType;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.regex.Pattern;

/** 插件和主动提醒共用的命令声明。只保存目标编码、显示意图和业务参数，触发词在出站时解析。 */
public record RelatedCommand(String targetCode, String title, CommandDisplay display, List<Argument> arguments) {
    private static final Pattern TARGET_CODE = Pattern.compile("[a-zA-Z0-9][a-zA-Z0-9_-]{0,79}");
    private static final RelatedParameter QUERY =
        new RelatedParameter("query", ParameterType.QUERY, BotMessageConstants.MAX_COMMAND_ACTION_LENGTH);

    /** 业务已组装完整筛选条件时使用。不能安全回发的可选操作不影响原始查询结果。 */
    public static Optional<RelatedCommand> query(String targetCode, String title, CommandDisplay display,
        String arguments) {
        if (!QUERY.accepts(arguments) || CharSequenceUtil.isBlank(title)
            || title.length() > BotMessageConstants.MAX_BUTTON_LABEL_LENGTH)
            return Optional.empty();
        return Optional.of(new RelatedCommand(targetCode, title, display, List.of(new Argument(QUERY, arguments))));
    }

    /**
     * 固定参数顺序。可能包含空格的参数只能出现在末尾，防止回发时发生歧义。
     *
     * @param targetCode 目标编码
     * @param title 标题
     * @param display 由渠道决定具体呈现方式时使用的展示意图
     * @param arguments 参数
     */
    public RelatedCommand {
        Objects.requireNonNull(display, "display");
        if (targetCode == null || !TARGET_CODE.matcher(targetCode).matches() || CharSequenceUtil.isBlank(title)
            || title.length() > BotMessageConstants.MAX_BUTTON_LABEL_LENGTH)
            throw new SystemException(CommandErrorCode.DELIVERY_PLAN_INVALID, "Invalid related command");
        arguments = List.copyOf(Objects.requireNonNull(arguments, "arguments"));
        if (arguments.size() > 8 || arguments.stream().limit(Math.max(0, arguments.size() - 1))
            .anyMatch(argument -> argument.parameter().type() == ParameterType.TEXT
                || argument.parameter().type() == ParameterType.QUERY))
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
