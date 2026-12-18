package com.nnm.bot.core.group.repository;

import com.nnm.bot.core.group.domain.BotGroupMember;
import com.nnm.bot.core.group.pojo.dto.BotGroupMemberCountDTO;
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

    /**
     * 按群组标识查找机器人业务群成员，并按标识升序排序。
     *
     * @param groupId 群组标识
     * @return 匹配到的机器人业务群成员列表
     */
    List<BotGroupMember> findAllByGroupIdOrderByIdAsc(Long groupId);

    /**
     * 按标识在集合中与已启用查找机器人业务群成员。
     *
     * @param ids 标识集合
     * @return 匹配到的机器人业务群成员列表
     */
    List<BotGroupMember> findAllByIdInAndEnabledTrue(Collection<Long> ids);

    /**
     * 按群组标识统计机器人业务群成员。
     *
     * @param groupId 群组标识
     * @return 符合条件的记录条数
     */
    long countByGroupId(Long groupId);

    /**
     * 按群组标识与QQ标识查找机器人业务群成员。
     *
     * @param groupId 群组标识
     * @param qqId QQ标识
     * @return 匹配到的结果，找不到时为空
     */
    Optional<BotGroupMember> findByGroupIdAndQqId(Long groupId, String qqId);

    /**
     * 按群组标识与群成员 OpenID查找机器人业务群成员。
     *
     * @param groupId 群组标识
     * @param memberOpenid 群成员 OpenID
     * @return 匹配到的结果，找不到时为空
     */
    Optional<BotGroupMember> findByGroupIdAndMemberOpenid(Long groupId, String memberOpenid);

    /** 解绑官方实例时注销该 AppID 的成员 OpenID，保留 QQ 与账目。 */
    @Modifying(flushAutomatically = true)
    @Query("""
        update BotGroupMember m set m.memberOpenid = null, m.qqBoundAt = null, m.version = m.version + 1
        where m.groupId = :groupId and m.memberOpenid is not null
        """)
    void clearOfficialIdentities(Long groupId);

    /**
     * 按标识与群组标识查找机器人业务群成员。
     *
     * @param id 目标机器人业务群成员的标识
     * @param groupId 群组标识
     * @return 匹配到的结果，找不到时为空
     */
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

    /**
     * 按群组标识删除机器人业务群成员。
     *
     * @param groupId 群组标识
     */
    void deleteAllByGroupId(Long groupId);

    /** 按群聚合，不加载成员实体。 */
    @Query("select m.groupId, count(m) from BotGroupMember m group by m.groupId")
    List<BotGroupMemberCountDTO> countMembersByGroup();
}
