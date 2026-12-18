package com.nnm.bot.core.group.service;

import com.nnm.bot.core.group.pojo.dto.PointBalanceDTO;
import com.nnm.bot.core.group.pojo.dto.PointChangeResultDTO;
import com.nnm.bot.core.group.pojo.dto.PointOperationDTO;
import java.util.Optional;

/** 群组积分账户能力，签到、命令成本和后台调整共享此边界。 */
public interface PointAccountService {

    /**
     * 返回{@code earn}。
     *
     * @param operation 操作
     * @return 积分变化结果
     */
    PointChangeResultDTO earn(PointOperationDTO operation);

    /**
     * 返回{@code spend}。
     *
     * @param operation 操作
     * @return 积分变化结果
     */
    PointChangeResultDTO spend(PointOperationDTO operation);

    /**
     * 返回{@code adjust}。
     *
     * @param groupId 群组标识
     * @param memberId 群成员标识
     * @param targetPoints 目标积分
     * @param idempotencyKey 幂等键
     * @param description 说明
     * @return 积分变化结果
     */
    PointChangeResultDTO adjust(long groupId, long memberId, long targetPoints, String idempotencyKey,
        String description);

    /** 按群成员统计已结算的签到天数。 */
    long countSignInDays(long groupId, long memberId);

    /**
     * 返回余额。
     *
     * @param groupId 群组标识
     * @param memberId 群成员标识
     * @return 匹配到的结果，找不到时为空
     */
    Optional<PointBalanceDTO> balance(long groupId, long memberId);

    /**
     * 按幂等键检查是否存在积分账号。
     *
     * @param idempotencyKey 幂等键
     * @return 检查通过时返回 true
     */
    boolean existsByIdempotencyKey(String idempotencyKey);
}
