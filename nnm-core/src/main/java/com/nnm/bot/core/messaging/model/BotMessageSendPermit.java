package com.nnm.bot.core.messaging.model;

/** 预留在创建请求前转为已使用；只有协议明确未接受时才归还。 */
public interface BotMessageSendPermit extends AutoCloseable {

    /** 返回协议分配的消息序号；不需要额度的平台返回空值。 */
    Integer messageSequence();

    /** 在创建平台消息请求前将预留额度标记为已使用。 */
    void beforeSend();

    /** 平台明确拒绝创建消息时归还预留额度。 */
    void rejected();

    /** 释放尚未使用的预留额度；重复关闭应无副作用。 */
    @Override
    void close();

    /**
     * 创建不执行额度管理的生命周期句柄。
     *
     * @return 所有操作均为空操作的许可
     */
    static BotMessageSendPermit unrestricted() {
        return new BotMessageSendPermit() {
            /**
             * 返回当前回复在平台提交顺序中的消息序号。
             *
             * @return 消息序号
             */
            @Override
            public Integer messageSequence() {
                return null;
            }

            /** 在发送前检查本次操作仍满足平台的发送条件。 */
            @Override
            public void beforeSend() {}

            /** 机器人消息发送许可在此实现中无需执行额外操作。 */
            @Override
            public void rejected() {}

            /** 机器人消息发送许可在此实现中无需执行额外操作。 */
            @Override
            public void close() {}
        };
    }
}
