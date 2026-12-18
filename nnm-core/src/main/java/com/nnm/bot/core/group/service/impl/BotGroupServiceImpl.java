package com.nnm.bot.core.group.service.impl;

import com.nnm.bot.core.group.domain.BotGroup;
import com.nnm.bot.core.group.event.BotGroupDeletingEvent;
import com.nnm.bot.core.group.repository.BotGroupBotRepository;
import com.nnm.bot.core.group.repository.BotGroupMemberMergeRepository;
import com.nnm.bot.core.group.repository.BotGroupMemberRepository;
import com.nnm.bot.core.group.repository.BotGroupPointTransactionRepository;
import com.nnm.bot.core.group.repository.BotGroupRepository;
import com.nnm.bot.core.group.service.BotGroupService;
import jakarta.annotation.Resource;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** 逻辑群目录、拓扑写锁与群组整体清理，写入复用调用方事务。 */
@Service
public class BotGroupServiceImpl implements BotGroupService {
    /** 逻辑群目录、拓扑写锁与群组整体清理。 */
    @Resource
    private BotGroupRepository botGroupRepository;
    /** 清理成员积分流水。 */
    @Resource
    private BotGroupPointTransactionRepository botGroupPointTransactionRepository;
    /** 清理成员合并关系。 */
    @Resource
    private BotGroupMemberMergeRepository botGroupMemberMergeRepository;
    /** 在删除事务内同步通知订阅方。 */
    @Resource
    private ApplicationEventPublisher applicationEventPublisher;
    /** 清理群绑定。 */
    @Resource
    private BotGroupBotRepository botGroupBotRepository;
    /** 锁定并清理成员。 */
    @Resource
    private BotGroupMemberRepository botGroupMemberRepository;

    /** {@inheritDoc} */
    @Override
    public List<BotGroup> groupsByName() {
        return botGroupRepository.findAllByOrderByNameAscIdAsc();
    }

    /** {@inheritDoc} */
    @Override
    public List<BotGroup> topologyGroups() {
        return botGroupRepository.findAll();
    }

    /** {@inheritDoc} */
    @Override
    public List<BotGroup> findGroups(Collection<Long> groupIds) {
        return botGroupRepository.findAllById(groupIds);
    }

    /** {@inheritDoc} */
    @Override
    public Optional<BotGroup> findGroup(Long groupId) {
        return botGroupRepository.findById(groupId);
    }

    /** {@inheritDoc} */
    @Override
    public boolean groupExists(Long groupId) {
        return botGroupRepository.existsById(groupId);
    }

    /** {@inheritDoc} */
    @Override
    public Optional<BotGroup> findByOneBotGroupId(String groupNumber) {
        return botGroupRepository.findByOneBotGroupId(groupNumber);
    }

    /** {@inheritDoc} */
    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public Optional<BotGroup> lockByOneBotGroupId(String groupNumber) {
        return botGroupRepository.findIdByOneBotGroupId(groupNumber).flatMap(botGroupRepository::lockMemberIdentities);
    }

    /** {@inheritDoc} */
    @Override
    public Optional<BotGroup> findOfficialGroup(Long instanceId, String openid) {
        return botGroupRepository.findByQqOfficialBotInstanceIdAndQqOfficialGroupOpenid(instanceId, openid);
    }

    /** {@inheritDoc} */
    @Override
    public boolean usesOfficialInstance(Long instanceId) {
        return botGroupRepository.existsByQqOfficialBotInstanceId(instanceId);
    }

    /** {@inheritDoc} */
    @Override
    public boolean usesTheme(long themeId) {
        return botGroupRepository.existsByTemplateThemeId(themeId);
    }

    /** {@inheritDoc} */
    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public List<BotGroup> lockTopology() {
        return botGroupRepository.lockTopology();
    }

    /** {@inheritDoc} */
    @Override
    public BotGroup saveGroup(BotGroup botGroup) {
        return botGroupRepository.save(botGroup);
    }

    /** {@inheritDoc} */
    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void flushThemeChanges() {
        botGroupRepository.flush();
    }

    /** {@inheritDoc} */
    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void deleteGroup(long groupId) {
        botGroupMemberRepository.lockIdsByGroupId(groupId);
        applicationEventPublisher.publishEvent(new BotGroupDeletingEvent(groupId));
        botGroupPointTransactionRepository.deleteAllByGroupId(groupId);
        botGroupMemberMergeRepository.deleteAllByGroupId(groupId);
        botGroupBotRepository.deleteAllByGroup_Id(groupId);
        botGroupMemberRepository.deleteAllByGroupId(groupId);
        botGroupMemberRepository.flush();
        botGroupRepository.deleteById(groupId);
    }
}
