package com.nnm.bot.core.plugin.api;

import cn.hutool.core.text.CharSequenceUtil;
import com.nnm.bot.common.error.ErrorCode;

/**
 * 命令访问责任链的稳定判定结果。
 *
 * @param allowed 是否允许继续执行
 * @param reason 用于日志的拒绝原因
 * @param error 拒绝时可回复给调用者的业务错误，静默拒绝时为空
 */
public record CommandAccessDecision(boolean allowed, String reason, ErrorCode error) {

    /**
     * 初始化命令访问判定结果持有的状态与依赖。
     *
     * @param allowed 是否允许
     * @param reason 原因
     * @param error 触发本次处理的异常或失败原因
     */
    public CommandAccessDecision {
        reason = CharSequenceUtil.blankToDefault(reason, "");
    }

    /**
     * 返回许可。
     *
     * @return 命令访问判定结果
     */
    public static CommandAccessDecision permit() {
        return new CommandAccessDecision(true, "", null);
    }

    /**
     * 返回已拒绝。
     *
     * @param reason 原因
     * @return 命令访问判定结果
     */
    public static CommandAccessDecision denied(String reason) {
        return new CommandAccessDecision(false, reason, null);
    }

    /**
     * 创建可向命令调用者回复的拒绝结果。
     *
     * @param error 对用户公开的稳定错误
     * @return 拒绝结果
     */
    public static CommandAccessDecision denied(ErrorCode error) {
        return new CommandAccessDecision(false, error.getMessage(), error);
    }
}
