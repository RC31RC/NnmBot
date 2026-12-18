package com.nnm.bot.admin.service.bot.group.impl;

import cn.hutool.core.util.StrUtil;
import com.nnm.bot.admin.service.bot.group.BotGroupMemberSyncService;
import com.nnm.bot.core.channel.constant.BotPlatform;
import com.nnm.bot.core.channel.model.BotChannelInstanceRecord;
import com.nnm.bot.core.channel.model.BotChannelTarget;
import com.nnm.bot.core.channel.model.BotDiscoveredMember;
import com.nnm.bot.core.channel.model.BotMemberQueryResult;
import com.nnm.bot.core.channel.port.BotChannelInstanceProvider;
import com.nnm.bot.core.channel.runtime.BotChannelTargetSelector;
import com.nnm.bot.core.channel.runtime.BotScopeDiscoveryRouter;
import com.nnm.bot.core.channel.topology.BotTopologyStore;
import com.nnm.bot.core.group.domain.BotGroup;
import com.nnm.bot.core.group.domain.BotGroupMember;
import com.nnm.bot.core.group.service.BotGroupBindingService;
import com.nnm.bot.core.group.service.BotGroupMemberIdentityResolver;
import com.nnm.bot.core.group.service.BotGroupMemberService;
import jakarta.annotation.Resource;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

/** 按渠道身份同步群组成员，并在同一事务处理全量名单的离群差异。 */
@Slf4j
@Service
public class BotGroupMemberSyncServiceImpl implements BotGroupMemberSyncService {

    /** 按逻辑群组维护已有成员及积分账户关联。 */
    @Resource
    private BotGroupMemberService botGroupMemberService;

    /** 在名单返回后校验该机器人仍绑定到同一个群。 */
    @Resource
    private BotGroupBindingService botGroupBindingService;

    /** 与命令的建档和绑定共用群组行锁。 */
    @Resource
    private BotGroupMemberIdentityResolver botGroupMemberIdentityResolver;
    /** 从群组拓扑中查找当前生效的 OneBot 绑定。 */
    @Resource
    private BotTopologyStore botTopologyStore;
    /** 选取可读取群成员的 OneBot 渠道。 */
    @Resource
    private BotChannelTargetSelector botChannelTargetSelector;
    /** 读取绑定指向的运行时机器人实例。 */
    @Resource
    private BotChannelInstanceProvider botChannelInstanceProvider;
    /** 调用选定 OneBot 的成员列表接口获取群成员快照。 */
    @Resource
    private BotScopeDiscoveryRouter botScopeDiscoveryRouter;
    /** 将成员快照的写入与外部渠道读取分开。 */
    @Resource
    private TransactionTemplate transactionTemplate;

    /** 刷新{@code Connected}OneBot群组集合。 */
    @Override
    public void refreshConnectedOneBotGroups() {
        Map<Long, List<BotChannelTarget>> connected =
            botChannelTargetSelector.availableTargetsByGroup(botTopologyStore.snapshot().groups().keySet());
        if (connected.values().stream().flatMap(List::stream)
            .noneMatch(target -> target.instance().platform() == BotPlatform.ONEBOT)) {
            return;
        }
        Map<String, BotChannelInstanceRecord> records = botChannelInstanceProvider.findAll().stream()
            .collect(Collectors.toMap(BotChannelInstanceRecord::instanceId, Function.identity()));
        connected.forEach((groupId, candidates) -> candidates.stream()
            .filter(target -> target.instance().platform() == BotPlatform.ONEBOT).findFirst()
            .ifPresent(target -> refreshGroup(groupId, target, records.get(target.instance().instanceId()))));
    }

    /**
     * 刷新组。
     *
     * @param groupId 群组标识
     * @param botChannelTarget 机器人渠道目标
     * @param record 记录
     */
    private void refreshGroup(long groupId, BotChannelTarget botChannelTarget, BotChannelInstanceRecord record) {
        if (record == null || !record.enabled()) {
            return;
        }
        String scope = botChannelTarget.binding().getScopeKey();
        try {
            BotMemberQueryResult botMemberQueryResult = botScopeDiscoveryRouter.queryMembers(record, scope);
            if ((botMemberQueryResult.complete() || !botMemberQueryResult.members().isEmpty())
                && botChannelTargetSelector.isGroupTargetAvailable(groupId, botChannelTarget.key(), scope)) {
                // 外部查询在事务外，单群成员变更在同一个短事务内提交。
                transactionTemplate.executeWithoutResult(status -> {
                    BotGroup group = botGroupMemberIdentityResolver.lockForIdentityWrite(groupId);
                    if (group.isEnabled() && scope.equals(group.getOneBotGroupId())
                        && botGroupBindingService
                            .findInstanceBinding(groupId, botChannelTarget.binding().getBotInstanceId())
                            .filter(binding -> binding.isEnabled()
                                && binding.getId().equals(botChannelTarget.binding().getId()))
                            .isPresent()) {
                        reconcile(groupId, botMemberQueryResult.members(), botMemberQueryResult.complete());
                    }
                });
            }
        } catch (RuntimeException failure) {
            log.warn("OneBot 群成员定期同步失败 groupId={}", groupId, failure);
        }
    }

    /**
     * 同步渠道群成员快照，更新本地成员关系。
     *
     * @param groupId 群组标识
     * @param discoveredMembers {@code discovered}成员集合
     * @param membersComplete 成员集合完成
     */
    @Override
    @Transactional
    public void synchronize(long groupId, List<BotDiscoveredMember> discoveredMembers, boolean membersComplete) {
        botGroupMemberIdentityResolver.lockForIdentityWrite(groupId);
        reconcile(groupId, discoveredMembers, membersComplete);
    }

    /**
     * 处理{@code reconcile}相关状态。
     *
     * @param groupId 群组标识
     * @param discoveredMembers {@code discovered}成员集合
     * @param membersComplete 成员集合完成
     */
    private void reconcile(long groupId, List<BotDiscoveredMember> discoveredMembers, boolean membersComplete) {
        Set<String> discoveredIds = new HashSet<>();
        discoveredMembers.forEach(discovered -> {
            if (StrUtil.isBlank(discovered.platformUserId())) {
                return;
            }
            discoveredIds.add(discovered.platformUserId());
            findOrCreate(groupId, discovered.platformUserId());
        });

        if (membersComplete) {
            removeMissingOneBotMembers(groupId, discoveredIds);
        }
    }

    /**
     * 处理成员已加入相关状态。
     *
     * @param groupId 群组标识
     * @param qqId QQ标识
     */
    @Override
    @Transactional
    public void memberJoined(long groupId, String qqId) {
        botGroupMemberIdentityResolver.lockForIdentityWrite(groupId);
        findOrCreate(groupId, qqId).setEnabled(true);
    }

    /**
     * 查找或创建。
     *
     * @param groupId 群组标识
     * @param qqId QQ标识
     * @return 机器人业务群成员
     */
    private BotGroupMember findOrCreate(long groupId, String qqId) {
        return botGroupMemberService.findByQqId(groupId, qqId).orElseGet(() -> {
            BotGroupMember member = new BotGroupMember();
            member.setGroupId(groupId);
            member.setQqId(qqId);
            return botGroupMemberService.saveMember(member);
        });
    }

    /**
     * 处理{@code remove}相关状态。
     *
     * @param groupId 群组标识
     * @param platformUserId 平台用户标识
     */
    @Override
    @Transactional
    public void remove(long groupId, String platformUserId) {
        botGroupMemberIdentityResolver.lockForIdentityWrite(groupId);
        botGroupMemberService.findByQqId(groupId, platformUserId)
            .ifPresent(member -> member.setEnabled(false));
    }

    /**
     * 移除{@code Missing}OneBot成员集合。
     *
     * @param groupId 群组标识
     * @param discoveredIds {@code discovered}标识集合
     */
    private void removeMissingOneBotMembers(long groupId, Set<String> discoveredIds) {
        botGroupMemberService.membersOfGroup(groupId).stream()
            .filter(member -> member.getQqId() != null && !discoveredIds.contains(member.getQqId()))
            .forEach(member -> member.setEnabled(false));
    }
}
