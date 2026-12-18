package com.nnm.bot.core.group.repository;

import com.nnm.bot.core.group.domain.BotGroupPointTransaction;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

/** 以幂等键查询和更新群组积分流水。 */
public interface BotGroupPointTransactionRepository extends JpaRepository<BotGroupPointTransaction, Long> {

    /** 只统计该群成员已入账的指定类型流水。 */
    long countByGroupIdAndMemberIdAndTransactionType(long groupId, long memberId, String transactionType);

    /**
     * 按群组标识删除机器人业务群积分事务。
     *
     * @param groupId 群组标识
     */
    void deleteAllByGroupId(Long groupId);

    /**
     * 按群组标识与群成员标识删除机器人业务群积分事务。
     *
     * @param groupId 群组标识
     * @param memberId 群成员标识
     */
    void deleteAllByGroupIdAndMemberId(Long groupId, Long memberId);

    /**
     * 按幂等键查找机器人业务群积分事务。
     *
     * @param idempotencyKey 幂等键
     * @return 匹配到的结果，找不到时为空
     */
    Optional<BotGroupPointTransaction> findByIdempotencyKey(String idempotencyKey);

    /**
     * 按幂等键检查是否存在机器人业务群积分事务。
     *
     * @param idempotencyKey 幂等键
     * @return 检查通过时返回 true
     */
    boolean existsByIdempotencyKey(String idempotencyKey);

    /**
     * 按群成员标识检查是否存在机器人业务群积分事务。
     *
     * @param memberId 群成员标识
     * @return 检查通过时返回 true
     */
    boolean existsByMemberId(Long memberId);

    /**
     * 更新群成员标识。
     *
     * @param groupId 群组标识
     * @param sourceMemberId 来源群成员标识
     * @param targetMemberId 目标群成员标识
     * @return 更新群成员标识
     */
    @Modifying(flushAutomatically = true)
    @Query("update BotGroupPointTransaction t set t.memberId = :targetMemberId "
        + "where t.groupId = :groupId and t.memberId = :sourceMemberId")
    int updateMemberId(@Param("groupId") Long groupId, @Param("sourceMemberId") Long sourceMemberId,
        @Param("targetMemberId") Long targetMemberId);
}
