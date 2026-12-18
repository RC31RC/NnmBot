package com.nnm.bot.core.group.service;

import com.nnm.bot.core.group.domain.BotGroupMember;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** 群成员身份、订阅目标与成员清理。 */
public interface BotGroupMemberService {
    /** 为管理端批量统计群人数，无成员的群不在结果中。 */
    Map<Long, Long> countMembersByGroup();

    /** 按标识顺序读取指定群的成员。 */
    List<BotGroupMember> membersOfGroup(Long groupId);

    /** 批量查询仍可接收订阅的成员。 */
    List<BotGroupMember> enabledMembers(Collection<Long> memberIds);

    /** 按真实群与 QQ 号定位成员。 */
    Optional<BotGroupMember> findByQqId(Long groupId, String qqId);

    /** 按站内标识读取成员，不取得写锁。 */
    Optional<BotGroupMember> findMember(Long memberId);

    /** 在调用事务内锁定指定群的成员。 */
    Optional<BotGroupMember> lockMember(Long memberId, Long groupId);

    /** 只锁成员主键，避免刷新外层事务的受管实体。 */
    Optional<Long> lockMemberId(Long memberId, Long groupId);

    /** 官方渠道解绑时清理该群的旧身份。 */
    void clearOfficialIdentities(Long groupId);

    /** 保存群成员资料。 */
    BotGroupMember saveMember(BotGroupMember botGroupMember);

    /** 持有成员锁后同步清理订阅、账目及合并关系。 */
    void deleteMember(BotGroupMember botGroupMember);

    /** 按群内的官方渠道身份查找成员。 */
    Optional<BotGroupMember> findByOfficialOpenid(Long groupId, String memberOpenid);
}
