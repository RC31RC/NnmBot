package com.nnm.bot.core.plugin.api;

import com.nnm.bot.core.plugin.constant.CommandExecutionConstants.CommandErrorCode;
import com.nnm.bot.common.error.SystemException;
import cn.hutool.core.text.CharSequenceUtil;

/**
 * 命令积分预处理结果只携带业务标识，不泄漏 JPA 实体或事务上下文。
 *
 * @param allowed 是否允许继续执行
 * @param rewardPoints 命令成功后应奖励的积分
 * @param rewardReference 奖励流水幂等引用
 * @param message 拒绝或提示信息
 */
public record CommandCostReservationDTO(boolean allowed, long rewardPoints, String rewardReference, String message) {

    /**
     * 构造命令消耗积分预留DTO，校验其输入约束。
     *
     * @param allowed 是否允许
     * @param rewardPoints 奖励积分
     * @param rewardReference 奖励引用
     * @param message 消息
     */
    public CommandCostReservationDTO {
        if (rewardPoints < 0) {
            throw new SystemException(CommandErrorCode.SETTLEMENT_INCONSISTENT,
                "Command reward points must not be negative");
        }
    }

    /**
     * 返回{@code none}。
     *
     * @return 命令消耗积分预留
     */
    public static CommandCostReservationDTO none() {
        return new CommandCostReservationDTO(true, 0, null, null);
    }

    /**
     * 返回已拒绝。
     *
     * @param message 消息
     * @return 命令消耗积分预留
     */
    public static CommandCostReservationDTO denied(String message) {
        return new CommandCostReservationDTO(false, 0, null, message);
    }

    /**
     * 返回已审核。
     *
     * @param rewardPoints 奖励积分
     * @param rewardReference 奖励引用
     * @return 命令消耗积分预留
     */
    public static CommandCostReservationDTO approved(long rewardPoints, String rewardReference) {
        return new CommandCostReservationDTO(true, rewardPoints, rewardReference, null);
    }

    /**
     * 检查{@code rewarding}是否满足条件。
     *
     * @return 检查通过时返回 true
     */
    public boolean rewarding() {
        return rewardPoints > 0 && rewardReference != null && !CharSequenceUtil.isBlank(rewardReference);
    }
}
