package com.nnm.bot.core.plugin.execution.advice;

import cn.hutool.core.text.CharSequenceUtil;

import com.nnm.bot.core.plugin.api.CommandResult;
import com.nnm.bot.common.error.SystemException;
import com.nnm.bot.core.plugin.constant.CommandExecutionConstants.CommandErrorCode;

import java.util.Objects;

/** 显式区分完整命令回复、纯文字提示和静默处理；不决定事务或异常传播。 */
public sealed interface BotFailureReply
    permits BotFailureReply.Command, BotFailureReply.Notice, BotFailureReply.Silent {

    record Command(CommandResult result) implements BotFailureReply {
        /**
         * 初始化命令持有的状态与依赖。
         *
         * @param result 当前操作使用的命令结果
         */
        public Command {
            Objects.requireNonNull(result, "result");
        }
    }

    record Notice(String text) implements BotFailureReply {
        /**
         * 初始化通知持有的状态与依赖。
         *
         * @param text 文本
         */
        public Notice {
            if (text == null || CharSequenceUtil.isBlank(text))
                throw new SystemException(CommandErrorCode.ADVICE_CONFIGURATION_INVALID,
                    "BotExceptionAdvice must provide non-blank notice text");
        }
    }

    record Silent() implements BotFailureReply {
    }

    /**
     * 返回命令。
     *
     * @param result 当前操作使用的命令结果
     * @return 命令
     */
    static Command command(CommandResult result) {
        return new Command(result);
    }

    /**
     * 返回通知。
     *
     * @param text 文本
     * @return 通知
     */
    static Notice notice(String text) {
        return new Notice(text);
    }

    /**
     * 返回{@code silent}。
     *
     * @return {@code Silent}
     */
    static Silent silent() {
        return new Silent();
    }
}
