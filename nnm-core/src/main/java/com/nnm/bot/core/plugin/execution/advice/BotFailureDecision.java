package com.nnm.bot.core.plugin.execution.advice;

import com.nnm.bot.core.plugin.constant.CommandExecutionConstants.FailurePropagation;

import java.util.Objects;

/** 异常映射结果；回复内容与是否继续向外报告失败是两个独立维度。 */
public record BotFailureDecision(BotFailureReply reply, FailurePropagation propagation) {
    /**
     * 初始化机器人失败判定结果持有的状态与依赖。
     *
     * @param reply 回复
     * @param propagation {@code propagation}
     */
    public BotFailureDecision {
        Objects.requireNonNull(reply, "reply");
        Objects.requireNonNull(propagation, "propagation");
    }

    /**
     * 返回完成。
     *
     * @param reply 回复
     * @return 机器人失败判定结果
     */
    public static BotFailureDecision complete(BotFailureReply reply) {
        return new BotFailureDecision(reply, FailurePropagation.COMPLETE);
    }

    /**
     * 返回{@code rethrow}。
     *
     * @param reply 回复
     * @return 机器人失败判定结果
     */
    public static BotFailureDecision rethrow(BotFailureReply reply) {
        return new BotFailureDecision(reply, FailurePropagation.RETHROW);
    }
}
