package com.nnm.bot.core.plugin.api;

import com.nnm.bot.core.messaging.model.BotMessageContext;

/**
 * 群组积分执行前置条件的 SPI。core 提供固定实现，是否扣费或奖励由命令积分配置决定。
 */
public interface CommandCostGuard {

    /**
     * 在耗时任务前检查积分前置条件；余额及幂等性最终以结算事务为准。
     *
     * @param context 当前调用上下文
     * @param descriptor 命令元数据
     * @param cost 同一命令配置快照中的积分规则
     */
    default void checkCostAvailability(BotMessageContext context, CommandDescriptor descriptor,
        CommandCostConfigurationDTO cost) {}

    /**
     * 在命令处理前预留配置要求的群组积分。
     *
     * @param context 当前调用上下文
     * @param descriptor 命令元数据
     * @param cost 同一命令配置快照中的积分规则
     * @return 业务准入与成功奖励所需的信息
     */
    CommandCostReservationDTO reserve(BotMessageContext context, CommandDescriptor descriptor,
        CommandCostConfigurationDTO cost);

    /**
     * 根据业务结果结算积分，并返回可能附带结算说明的结果。
     *
     * @param context 当前调用上下文
     * @param descriptor 命令元数据
     * @param reservation 预留凭据
     * @param result 命令业务结果
     * @return 交由回复链处理的结果
     */
    default CommandResult commit(BotMessageContext context, CommandDescriptor descriptor,
        CommandCostReservationDTO reservation, CommandResult result) {
        return result;
    }

}
