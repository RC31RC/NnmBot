package com.nnm.bot.core.group.service.impl;

import com.nnm.bot.core.group.domain.BotGroupMember;
import com.nnm.bot.core.group.event.BotGroupMemberDeletingEvent;
import com.nnm.bot.core.group.pojo.dto.BotGroupMemberCountDTO;
import com.nnm.bot.core.group.repository.BotGroupMemberMergeRepository;
import com.nnm.bot.core.group.repository.BotGroupMemberRepository;
import com.nnm.bot.core.group.repository.BotGroupPointTransactionRepository;
import com.nnm.bot.core.group.service.BotGroupMemberService;
import jakarta.annotation.Resource;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** 群成员身份、订阅目标与成员清理，写入复用调用方事务。 */
@Service
public class BotGroupMemberServiceImpl implements BotGroupMemberService {
    /** 群成员身份、订阅目标与成员清理。 */
    @Resource
    private BotGroupMemberRepository botGroupMemberRepository;
    /** 清理成员积分流水。 */
    @Resource
    private BotGroupPointTransactionRepository botGroupPointTransactionRepository;
    /** 清理成员合并关系。 */
    @Resource
    private BotGroupMemberMergeRepository botGroupMemberMergeRepository;
    /** 在删除事务内同步通知订阅方。 */
    @Resource
    private ApplicationEventPublisher applicationEventPublisher;

    /** {@inheritDoc} */
    @Override
    public Map<Long, Long> countMembersByGroup() {
        return botGroupMemberRepository.countMembersByGroup().stream()
            .collect(Collectors.toMap(BotGroupMemberCountDTO::groupId, BotGroupMemberCountDTO::memberCount));
    }

    /** {@inheritDoc} */
    @Override
    public List<BotGroupMember> membersOfGroup(Long groupId) {
        return botGroupMemberRepository.findAllByGroupIdOrderByIdAsc(groupId);
    }

    /** {@inheritDoc} */
    @Override
    public List<BotGroupMember> enabledMembers(Collection<Long> memberIds) {
        return botGroupMemberRepository.findAllByIdInAndEnabledTrue(memberIds);
    }

    /** {@inheritDoc} */
    @Override
    public Optional<BotGroupMember> findByQqId(Long groupId, String qqId) {
        return botGroupMemberRepository.findByGroupIdAndQqId(groupId, qqId);
    }

    /** {@inheritDoc} */
    @Override
    public Optional<BotGroupMember> findMember(Long memberId) {
        return botGroupMemberRepository.findById(memberId);
    }

    /** {@inheritDoc} */
    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public Optional<BotGroupMember> lockMember(Long memberId, Long groupId) {
        return botGroupMemberRepository.findByIdAndGroupId(memberId, groupId);
    }

    /** {@inheritDoc} */
    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public Optional<Long> lockMemberId(Long memberId, Long groupId) {
        return botGroupMemberRepository.lockIdByIdAndGroupId(memberId, groupId);
    }

    /** {@inheritDoc} */
    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void clearOfficialIdentities(Long groupId) {
        botGroupMemberRepository.clearOfficialIdentities(groupId);
    }

    /** {@inheritDoc} */
    @Override
    public BotGroupMember saveMember(BotGroupMember botGroupMember) {
        return botGroupMemberRepository.save(botGroupMember);
    }

    /** {@inheritDoc} */
    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void deleteMember(BotGroupMember botGroupMember) {
        Long groupId = botGroupMember.getGroupId();
        Long memberId = botGroupMember.getId();
        applicationEventPublisher.publishEvent(new BotGroupMemberDeletingEvent(groupId, memberId));
        botGroupPointTransactionRepository.deleteAllByGroupIdAndMemberId(groupId, memberId);
        botGroupMemberMergeRepository.deleteAliases(groupId, memberId);
        botGroupMemberRepository.delete(botGroupMember);
    }

    /** 按群内的官方渠道身份查找成员。 */
    @Override
    public Optional<BotGroupMember> findByOfficialOpenid(Long groupId, String memberOpenid) {
        return botGroupMemberRepository.findByGroupIdAndMemberOpenid(groupId, memberOpenid);
    }
}
