package com.nnm.bot.core.group.repository;

import com.nnm.bot.core.group.domain.BotFencer;
import com.nnm.bot.core.group.pojo.dto.FencingParticipantDTO;
import com.nnm.bot.core.group.pojo.dto.FencingRankDTO;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

/** 每次只读当前群的角色和契约。 */
public interface BotFencerRepository extends JpaRepository<BotFencer, Long> {
    /** 通过已解析的群成员身份查找本人。 */
    Optional<BotFencer> findByGroupIdAndMemberId(long groupId, long memberId);

    /** 一次查全本次回复涉及的双方或契约成员，停用和跨群成员不生成提及。 */
    @Query("""
        select f.id, m.qqId, m.memberOpenid from BotFencer f
        join BotGroupMember m on m.id=f.memberId and m.groupId=f.groupId
        where f.groupId=:groupId and f.id in :ids and f.active=true and m.enabled=true
        """)
    List<FencingParticipantDTO> participants(long groupId, List<Long> ids);

    /** 只投影排名必要的信息，排除停用成员和零值，两榜同分按角色主键稳定排序。 */
    @Query("""
        select f.lengthCm, f.memberId, m.qqId, m.memberOpenid from BotFencer f
        join BotGroupMember m on m.id=f.memberId and m.groupId=f.groupId
        where f.groupId=:groupId and f.active=true and m.enabled=true and f.lengthCm > 0
        order by f.lengthCm desc, f.id
        """)
    List<FencingRankDTO> longest(long groupId, Pageable page);

    /** 负榜从最小的负数向零排列。 */
    @Query("""
        select f.lengthCm, f.memberId, m.qqId, m.memberOpenid from BotFencer f
        join BotGroupMember m on m.id=f.memberId and m.groupId=f.groupId
        where f.groupId=:groupId and f.active=true and m.enabled=true and f.lengthCm < 0
        order by f.lengthCm asc, f.id
        """)
    List<FencingRankDTO> shortest(long groupId, Pageable page);

    /** 已失效的契约不计入持有上限。 */
    List<BotFencer> findByGroupIdAndOwnerIdAndOwnedUntilAfterOrderById(long groupId, long ownerId, Instant now);

    /** 成员删除或角色合并时查找需要清理的归属关系。 */
    List<BotFencer> findByGroupIdAndOwnerId(long groupId, long ownerId);

    /** 群组删除时一并清理。 */
    void deleteAllByGroupId(long groupId);
}
