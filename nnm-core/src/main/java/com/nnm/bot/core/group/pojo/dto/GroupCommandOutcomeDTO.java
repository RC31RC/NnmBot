package com.nnm.bot.core.group.pojo.dto;

import java.util.Objects;

/** 群组命令的业务结果，不含渲染或渠道消息模型。 */
public record GroupCommandOutcomeDTO(String text, PointBalanceDTO balance, boolean rejected) {
    /**
     * 构造组命令结果DTO，校验其输入约束。
     *
     * @param text 文本
     * @param balance 余额
     * @param rejected 已拒绝
     */
    public GroupCommandOutcomeDTO {
        Objects.requireNonNull(text, "text");
    }

    /**
     * 返回已拒绝。
     *
     * @param text 文本
     * @return 组命令结果
     */
    public static GroupCommandOutcomeDTO rejected(String text) {
        return new GroupCommandOutcomeDTO(text, null, true);
    }

    /**
     * 返回已接受。
     *
     * @param text 文本
     * @return 组命令结果
     */
    public static GroupCommandOutcomeDTO accepted(String text) {
        return new GroupCommandOutcomeDTO(text, null, false);
    }

    /**
     * 返回包含指定余额的组命令结果DTO。
     *
     * @param text 文本
     * @param balance 余额
     * @return 组命令结果
     */
    public static GroupCommandOutcomeDTO withBalance(String text, PointBalanceDTO balance) {
        return new GroupCommandOutcomeDTO(text, Objects.requireNonNull(balance, "balance"), false);
    }
}
