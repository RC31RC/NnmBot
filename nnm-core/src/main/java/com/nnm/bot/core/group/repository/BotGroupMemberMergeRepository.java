package com.nnm.bot.core.group.repository;

import com.nnm.bot.core.group.domain.BotGroupMemberMerge;
import java.util.Optional;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.JpaRepository;

/** 维护群成员合并记录与源成员关联。 */
public interface BotGroupMemberMergeRepository extends JpaRepository<BotGroupMemberMerge, Long> {

    /**
     * 按群组标识删除机器人业务群成员合并。
     *
     * @param groupId 群组标识
     */
    void deleteAllByGroupId(Long groupId);

    /** 删除已删除成员的来源与目标别名。 */
    @Modifying
    @Query("""
        delete from BotGroupMemberMerge m where m.groupId = :groupId
            and (m.sourceMemberId = :memberId or m.targetMemberId = :memberId)
        """)
    void deleteAliases(Long groupId, Long memberId);

    /**
     * 按群组标识与来源群成员标识查找机器人业务群成员合并。
     *
     * @param groupId 群组标识
     * @param sourceMemberId 来源群成员标识
     * @return 匹配到的结果，找不到时为空
     */
    Optional<BotGroupMemberMerge> findByGroupIdAndSourceMemberId(Long groupId, Long sourceMemberId);
}
