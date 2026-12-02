package com.nnm.bot.core.plugin.api;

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

    public CommandCostReservationDTO {
        if (rewardPoints < 0) {
            throw new IllegalArgumentException("Command reward points must not be negative");
        }
    }

    public static CommandCostReservationDTO none() {
        return new CommandCostReservationDTO(true, 0, null, null);
    }

    public static CommandCostReservationDTO denied(String message) {
        return new CommandCostReservationDTO(false, 0, null, message);
    }

    public static CommandCostReservationDTO approved(long rewardPoints, String rewardReference) {
        return new CommandCostReservationDTO(true, rewardPoints, rewardReference, null);
    }

    public boolean rewarding() {
        return rewardPoints > 0 && rewardReference != null && !CharSequenceUtil.isBlank(rewardReference);
    }
}
