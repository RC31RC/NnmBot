package com.nnm.bot.core.group.repository;

import com.nnm.bot.core.group.domain.BotGroupPointTransaction;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

/** 以幂等键查询和更新群组积分流水。 */
public interface BotGroupPointTransactionRepository extends JpaRepository<BotGroupPointTransaction, Long> {

    void deleteAllByGroupId(Long groupId);

    void deleteAllByGroupIdAndMemberId(Long groupId, Long memberId);

    Optional<BotGroupPointTransaction> findByIdempotencyKey(String idempotencyKey);

    boolean existsByIdempotencyKey(String idempotencyKey);

    boolean existsByMemberId(Long memberId);

    @Modifying(flushAutomatically = true)
    @Query("update BotGroupPointTransaction t set t.memberId = :targetMemberId "
        + "where t.groupId = :groupId and t.memberId = :sourceMemberId")
    int updateMemberId(@Param("groupId") Long groupId, @Param("sourceMemberId") Long sourceMemberId,
        @Param("targetMemberId") Long targetMemberId);
}
