package com.nnm.bot.warframe.persistent.curated.repository.watch;

import com.nnm.bot.warframe.persistent.curated.pojo.entity.watch.WarframeGroupWatchRule;
import org.springframework.data.jpa.repository.JpaRepository;
import com.nnm.bot.warframe.persistent.curated.pojo.dto.watch.WarframeGroupWatchRuleDTO;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import java.util.Collection;
import java.util.List;
import java.util.Set;
import java.util.Optional;

/** 读取和认领群成员订阅。 */
public interface WarframeGroupWatchRuleRepository extends JpaRepository<WarframeGroupWatchRule, Long> {

    /**
     * 删除群组下全部订阅及其事件记忆。
     *
     * @param groupId 正在删除的逻辑群组主键。
     */
    void deleteAllByGroupId(Long groupId);

    /**
     * 按群组标识与群成员标识删除Warframe组订阅规则。
     *
     * @param groupId 群组标识
     * @param memberId 群成员标识
     */
    void deleteAllByGroupIdAndMemberId(Long groupId, Long memberId);

    /**
     * 按规则主键、群组和成员定位待维护的订阅规则。
     *
     * @param id 目标记录的本地主键。
     * @param groupId 订阅所属群组的本地主键。
     * @param memberId 订阅所属群成员的本地主键。
     * @return 匹配的业务结果；没有有效数据时为空。
     */
    Optional<WarframeGroupWatchRule> findByIdAndGroupIdAndMemberId(Long id, Long groupId, Long memberId);

    /**
     * 读取启用成员名下的启用规则，用于后台匹配。
     *
     * @return 按当前条件筛选或转换后的数据集合。
     */
    @Query("""
        select r from WarframeGroupWatchRule r
        where r.enabled = true and exists (
            select m.id from BotGroupMember m where m.id = r.memberId and m.groupId = r.groupId and m.enabled = true
        )
        """)
    List<WarframeGroupWatchRule> findActiveMemberRules();

    /** @param ids 已匹配的规则主键；@return 仍允许发送的规则主键。 */
    @Query("""
        select r.id from WarframeGroupWatchRule r
        where r.id in :ids and r.enabled = true and r.notifyEnabled = true
        """)
    Set<Long> findActiveNotificationIds(Collection<Long> ids);

    /**
     * 读取指定群组全部已启用的订阅规则投影。
     *
     * @param groupId 订阅所属群组的本地主键。
     * @return 按当前条件筛选或转换后的数据集合。
     */
    List<WarframeGroupWatchRuleDTO> findAllProjectedByGroupIdAndEnabledTrue(Long groupId);

    /**
     * 读取指定群组成员全部已启用的订阅规则投影。
     *
     * @param groupId 订阅所属群组的本地主键。
     * @param memberId 订阅所属群成员的本地主键。
     * @return 按当前条件筛选或转换后的数据集合。
     */
    List<WarframeGroupWatchRuleDTO> findAllProjectedByGroupIdAndMemberIdAndEnabledTrue(Long groupId, Long memberId);

    /**
     * 读取指定群组成员的全部待维护订阅规则。
     *
     * @param groupId 订阅所属群组的本地主键。
     * @param memberId 订阅所属群成员的本地主键。
     * @return 按当前条件筛选或转换后的数据集合。
     */
    List<WarframeGroupWatchRule> findAllByGroupIdAndMemberId(Long groupId, Long memberId);

    /**
     * 按群组成员及完整订阅条件定位已有规则，供写入时去重。
     *
     * @param groupId 订阅所属群组的本地主键。
     * @param memberId 订阅所属群成员的本地主键。
     * @param watchType 订阅监控类型。
     * @param watchKey 订阅监控键。
     * @param watchValue 订阅监控值。
     * @return 匹配的业务结果；没有有效数据时为空。
     */
    Optional<WarframeGroupWatchRule> findFirstByGroupIdAndMemberIdAndWatchTypeAndWatchKeyAndWatchValue(Long groupId,
        Long memberId, String watchType, String watchKey, String watchValue);

    /**
     * 读取指定成员在给定订阅类型和匹配值下的已启用规则。
     *
     * @param groupId 订阅所属群组的本地主键。
     * @param memberId 订阅所属群成员的本地主键。
     * @param watchType 订阅监控类型。
     * @param watchValue 订阅监控值。
     * @return 按当前条件筛选或转换后的数据集合。
     */
    List<WarframeGroupWatchRule> findAllByGroupIdAndMemberIdAndWatchTypeAndWatchValueAndEnabledTrue(Long groupId,
        Long memberId, String watchType, String watchValue);

    /**
     * 按成员和完整订阅条件读取已启用规则。
     *
     * @param groupId 订阅所属群组的本地主键。
     * @param memberId 订阅所属群成员的本地主键。
     * @param watchType 订阅监控类型。
     * @param watchKey 订阅监控键。
     * @param watchValue 订阅监控值。
     * @return 按当前条件筛选或转换后的数据集合。
     */
    List<WarframeGroupWatchRule> findAllByGroupIdAndMemberIdAndWatchTypeAndWatchKeyAndWatchValueAndEnabledTrue(
        Long groupId, Long memberId, String watchType, String watchKey, String watchValue);

    /**
     * 查询指定主键对应的首条记录。
     *
     * @param id 目标记录的本地主键。
     * @return 匹配的业务结果；没有有效数据时为空。
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<WarframeGroupWatchRule> findFirstById(Long id);

    /**
     * 读取指定群组成员的全部非受管订阅规则投影。
     *
     * @param groupId 订阅所属群组的本地主键。
     * @param memberId 订阅所属群成员的本地主键。
     * @return 按当前条件筛选或转换后的数据集合。
     */
    List<WarframeGroupWatchRuleDTO> findAllProjectedByGroupIdAndMemberId(Long groupId, Long memberId);
}
