package com.nnm.bot.core.group.pojo.dto;

/** 积分变更结果，重复幂等请求也返回当前余额。 */
public record PointChangeResultDTO(boolean allowed, boolean applied, PointBalanceDTO balance, Long transactionId,
    String message) {

    /**
     * 返回已拒绝。
     *
     * @param message 消息
     * @param balance 余额
     * @return 积分变化结果
     */
    public static PointChangeResultDTO denied(String message, PointBalanceDTO balance) {
        return new PointChangeResultDTO(false, false, balance, null, message);
    }

    /**
     * 返回{@code applied}。
     *
     * @param balance 余额
     * @param transactionId 事务标识
     * @return 积分变化结果
     */
    public static PointChangeResultDTO applied(PointBalanceDTO balance, Long transactionId) {
        return new PointChangeResultDTO(true, true, balance, transactionId, null);
    }

    /**
     * 返回{@code repeated}。
     *
     * @param balance 余额
     * @param transactionId 事务标识
     * @return 积分变化结果
     */
    public static PointChangeResultDTO repeated(PointBalanceDTO balance, Long transactionId) {
        return new PointChangeResultDTO(true, false, balance, transactionId, null);
    }
}
