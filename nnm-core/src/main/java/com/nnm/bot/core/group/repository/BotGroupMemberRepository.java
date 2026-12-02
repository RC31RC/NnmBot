package com.nnm.bot.core.group.repository;

import com.nnm.bot.core.group.domain.BotGroupMember;
import jakarta.persistence.LockModeType;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

/** 查询群成员身份、状态和积分操作所需记录。 */
public interface BotGroupMemberRepository extends JpaRepository<BotGroupMember, Long> {

    List<BotGroupMember> findAllByGroupIdOrderByIdAsc(Long groupId);

    List<BotGroupMember> findAllByIdInAndEnabledTrue(Collection<Long> ids);

    long countByGroupId(Long groupId);

    Optional<BotGroupMember> findByGroupIdAndQqId(Long groupId, String qqId);

    Optional<BotGroupMember> findByGroupIdAndMemberOpenid(Long groupId, String memberOpenid);

    /** 解绑官方实例时注销该 AppID 的成员 OpenID，保留 QQ 与账目。 */
    @Modifying(flushAutomatically = true)
    @Query("""
        update BotGroupMember m set m.memberOpenid = null, m.qqBoundAt = null, m.version = m.version + 1
        where m.groupId = :groupId and m.memberOpenid is not null
        """)
    void clearOfficialIdentities(Long groupId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<BotGroupMember> findByIdAndGroupId(Long id, Long groupId);

    /** 只锁主键，不把数据库新版本合并到外层事务已加载的旧实体中。 */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select m.id from BotGroupMember m where m.id = :id and m.groupId = :groupId")
    Optional<Long> lockIdByIdAndGroupId(Long id, Long groupId);

    /** 删群级联清理之前，停止这些成员上的并发积分和订阅写入。 */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select m.id from BotGroupMember m where m.groupId = :groupId order by m.id")
    List<Long> lockIdsByGroupId(Long groupId);

    void deleteAllByGroupId(Long groupId);
}
