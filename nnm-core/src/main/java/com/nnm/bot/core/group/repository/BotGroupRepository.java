package com.nnm.bot.core.group.repository;

import com.nnm.bot.core.group.domain.BotGroup;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Optional;

/** 查询群组并为拓扑变更提供串行写锁。 */
public interface BotGroupRepository extends JpaRepository<BotGroup, Long> {

    // 群组拓扑写入串行保护至事务提交，覆盖不同群组之间的变更。
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select g from BotGroup g order by g.id")
    List<BotGroup> lockTopology();

    /** 同群的身份创建、绑定与名单同步在同一事务内串行。 */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select g from BotGroup g where g.id = :groupId")
    Optional<BotGroup> lockMemberIdentities(Long groupId);

    List<BotGroup> findAllByOrderByNameAscIdAsc();

    Optional<BotGroup> findByOneBotGroupId(String oneBotGroupId);

    /** 按群号先查主键，之后加行锁时重新读取群组配置。 */
    @Query("select g.id from BotGroup g where g.oneBotGroupId = :oneBotGroupId")
    Optional<Long> findIdByOneBotGroupId(String oneBotGroupId);

    Optional<BotGroup> findByQqOfficialBotInstanceIdAndQqOfficialGroupOpenid(Long instanceId, String openid);

    boolean existsByQqOfficialBotInstanceId(Long instanceId);
}
