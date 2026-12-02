package com.nnm.bot.core.group.repository;

import com.nnm.bot.core.group.domain.BotGroupMemberMerge;
import java.util.Optional;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.JpaRepository;

/** 维护群成员合并记录与源成员关联。 */
public interface BotGroupMemberMergeRepository extends JpaRepository<BotGroupMemberMerge, Long> {

    void deleteAllByGroupId(Long groupId);

    /** 删除已删除成员的来源与目标别名。 */
    @Modifying
    @Query("""
        delete from BotGroupMemberMerge m where m.groupId = :groupId
            and (m.sourceMemberId = :memberId or m.targetMemberId = :memberId)
        """)
    void deleteAliases(Long groupId, Long memberId);

    Optional<BotGroupMemberMerge> findByGroupIdAndSourceMemberId(Long groupId, Long sourceMemberId);
}
