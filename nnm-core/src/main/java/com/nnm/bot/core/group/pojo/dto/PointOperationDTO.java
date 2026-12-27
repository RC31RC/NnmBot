package com.nnm.bot.core.group.pojo.dto;

import cn.hutool.core.text.CharSequenceUtil;

import com.nnm.bot.core.group.constant.GroupPointConstants.PointErrorCode;
import com.nnm.bot.common.validation.BusinessAssert;
import com.nnm.bot.core.group.constant.GroupPointConstants.TransactionType;

/** 一次积分变更的业务参数，不暴露 JPA 实体。 */
public record PointOperationDTO(long groupId, long memberId, TransactionType transactionType, long amount,
    String idempotencyKey) {

    /**
     * 构造积分操作DTO并初始化随结果传递的数据。
     *
     * @param groupId 群组标识
     * @param memberId 群成员标识
     * @param transactionType 事务类型
     * @param amount 数量
     * @param idempotencyKey 幂等键
     */
    public PointOperationDTO {
        BusinessAssert.isTrue(groupId > 0 && memberId > 0, PointErrorCode.ACCOUNT_ID_INVALID);
        BusinessAssert.notNull(transactionType, PointErrorCode.TRANSACTION_TYPE_REQUIRED);
        BusinessAssert.isTrue(
            amount > 0 || (amount == 0
                && (transactionType == TransactionType.ADMIN_ADJUST || transactionType == TransactionType.SIGN_IN)),
            PointErrorCode.AMOUNT_INVALID);
        idempotencyKey = requireText(idempotencyKey);
    }

    /**
     * 校验必需的文本。
     *
     * @param value 接受本次校验或规范化的值
     * @return 必需文本文本
     */
    private static String requireText(String value) {
        return CharSequenceUtil.trim(BusinessAssert.notBlank(value, PointErrorCode.IDEMPOTENCY_KEY_REQUIRED));
    }
}
