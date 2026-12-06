package com.nnm.bot.core.plugin.api;

import com.nnm.bot.common.error.SystemException;
import com.nnm.bot.core.plugin.constant.CommandExecutionConstants.CommandErrorCode;

/**
 * 命令积分规则投影。核心执行链只感知配置，不依赖具体存储模型。
 *
 * @param costEnabled 是否启用积分扣除
 * @param costPoints 单次执行扣除的积分数量
 * @param rewardEnabled 是否启用成功奖励
 * @param rewardPoints 单次成功执行奖励的积分数量
 */
public record CommandCostConfigurationDTO(boolean costEnabled, long costPoints, boolean rewardEnabled,
    long rewardPoints) {

    /**
     * 构造命令消耗积分配置DTO，校验其输入约束。
     *
     * @param costEnabled 消耗积分启用
     * @param costPoints 消耗积分积分
     * @param rewardEnabled 奖励启用
     * @param rewardPoints 奖励积分
     */
    public CommandCostConfigurationDTO {
        if (costPoints < 0) {
            throw new SystemException(CommandErrorCode.COMMAND_CONFIGURATION_INVALID,
                "Command cost points must not be negative");
        }
        if (rewardPoints < 0) {
            throw new SystemException(CommandErrorCode.COMMAND_CONFIGURATION_INVALID,
                "Command reward points must not be negative");
        }
    }

    /**
     * 返回{@code free}。
     *
     * @return 命令消耗积分配置
     */
    public static CommandCostConfigurationDTO free() {
        return new CommandCostConfigurationDTO(false, 0, false, 0);
    }

    /**
     * 检查{@code chargeable}是否满足条件。
     *
     * @return 检查通过时返回 true
     */
    public boolean chargeable() {
        return costEnabled && costPoints > 0;
    }

    /**
     * 检查{@code rewardable}是否满足条件。
     *
     * @return 检查通过时返回 true
     */
    public boolean rewardable() {
        return rewardEnabled && rewardPoints > 0;
    }

    /**
     * 检查有效是否满足条件。
     *
     * @return 检查通过时返回 true
     */
    public boolean active() {
        return chargeable() || rewardable();
    }
}
