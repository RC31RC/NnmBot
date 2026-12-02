package com.nnm.bot.admin.service.bot.group.impl;

import cn.hutool.core.util.StrUtil;

import com.nnm.bot.admin.constant.bot.BotManagementErrorCode;
import java.util.Objects;
import cn.hutool.core.util.NumberUtil;
import java.util.UUID;
import cn.hutool.core.util.ObjUtil;

import com.nnm.bot.admin.pojo.entity.bot.channel.BotChannelInstance;
import com.nnm.bot.admin.pojo.dto.bot.group.BotGroupBotSaveDTO;
import com.nnm.bot.admin.pojo.dto.bot.group.BotGroupBindingPreviewDTO;
import com.nnm.bot.core.channel.runtime.BotConnectionPlacementCoordinator;
import com.nnm.bot.core.channel.runtime.BotConnectionPlacementCoordinator.Plan;
import com.nnm.bot.admin.pojo.dto.bot.group.BotGroupBotUpdateDTO;
import com.nnm.bot.core.channel.runtime.ClusterBotRuntime;
import com.nnm.bot.core.channel.topology.BotTopologyInvalidator;
import org.springframework.beans.factory.ObjectProvider;
import com.nnm.bot.admin.pojo.dto.bot.group.BotGroupCreateDTO;
import com.nnm.bot.admin.pojo.dto.bot.group.BotGroupDTO;
import com.nnm.bot.admin.pojo.dto.bot.group.BotGroupMemberDTO;
import com.nnm.bot.admin.pojo.dto.bot.group.BotGroupMemberPointsUpdateDTO;
import com.nnm.bot.admin.pojo.dto.bot.group.BotGroupMemberUpdateDTO;
import com.nnm.bot.admin.pojo.dto.bot.group.BotGroupUpdateDTO;
import com.nnm.bot.admin.repository.bot.channel.BotChannelInstanceRepository;
import com.nnm.bot.admin.service.bot.group.BotGroupManagementService;
import com.nnm.bot.common.validation.BusinessAssert;
import com.nnm.bot.core.channel.model.BotChannelKey;
import com.nnm.bot.core.channel.model.BotChannelSnapshot;
import com.nnm.bot.core.channel.model.BotDiscoveredMember;
import com.nnm.bot.core.channel.registry.BotChannelRegistry;
import com.nnm.bot.core.channel.constant.BotPlatform;
import com.nnm.bot.core.channel.constant.BotChannelErrorCode;
import com.nnm.bot.core.group.domain.BotGroup;
import com.nnm.bot.core.group.domain.BotGroupBot;
import com.nnm.bot.core.group.domain.BotGroupMember;
import com.nnm.bot.core.group.service.BotGroupMemberIdentityResolver;
import com.nnm.bot.core.group.repository.BotGroupBotRepository;
import com.nnm.bot.core.group.repository.BotGroupMemberRepository;
import com.nnm.bot.core.group.repository.BotGroupPointTransactionRepository;
import com.nnm.bot.core.group.repository.BotGroupMemberMergeRepository;
import com.nnm.bot.core.group.event.BotGroupDeletingEvent;
import com.nnm.bot.core.group.event.BotGroupMemberDeletingEvent;
import org.springframework.context.ApplicationEventPublisher;
import com.nnm.bot.core.group.repository.BotGroupRepository;
import com.nnm.bot.core.group.service.PointAccountService;
import com.nnm.bot.admin.service.bot.group.BotGroupMemberSyncService;
import com.nnm.bot.common.error.BusinessException;
import com.nnm.bot.admin.repository.bot.command.BotTemplateThemeRepository;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 维护一个真实群聊的渠道标识，并分别授权各机器人实例提供服务。
 */
@Service
public class BotGroupManagementServiceImpl implements BotGroupManagementService {

    /** 保存逻辑群配置并以真实群号定位激活目标。 */
    @Resource
    private BotGroupRepository groupRepository;
    /** 维护逻辑群到授权机器人实例的绑定。 */
    @Resource
    private BotGroupBotRepository botRepository;
    /** 查找和维护逻辑群下的成员资料。 */
    @Resource
    private BotGroupMemberRepository memberRepository;
    /** 在删除关联数据时处理成员积分流水。 */
    @Resource
    private BotGroupPointTransactionRepository pointTransactionRepository;
    /** 维护成员合并记录，供合并和删除流程清理。 */
    @Resource
    private BotGroupMemberMergeRepository memberMergeRepository;
    /** 在写事务完成后向其他模块传递群组或成员变更。 */
    @Resource
    private ApplicationEventPublisher events;
    /** 处理成员身份变更涉及的积分账户。 */
    @Resource
    private PointAccountService pointAccountService;
    /** 平台成员名单的写入与离群清理。 */
    @Resource
    private BotGroupMemberSyncService memberSync;
    /** 读取逻辑群成员与渠道账号之间的身份关系。 */
    @Resource
    private BotGroupMemberIdentityResolver memberIdentities;
    /** 读取待绑定实例的渠道、账号及启用状态。 */
    @Resource
    private BotChannelInstanceRepository instanceRepository;
    /** 提供当前进程的机器人连接状态。 */
    @Resource
    private BotChannelRegistry channelRegistry;
    /** 取得集群内实例运行状态及所有权。 */
    @Resource
    private ObjectProvider<ClusterBotRuntime> clusterProvider;
    /** 在绑定变更后更新实例的连接分配。 */
    @Resource
    private ObjectProvider<BotConnectionPlacementCoordinator> placementCoordinator;
    /** 在数据提交后使各实例重读群组路由拓扑。 */
    @Resource
    private BotTopologyInvalidator topologyInvalidator;
    /** 校验逻辑群选择的图片主题仍可用。 */
    @Resource
    private BotTemplateThemeRepository templateThemeRepository;

    @Override
    public List<BotGroupDTO> list() {
        Map<Long, BotChannelInstance> instances = instanceRepository.findAll().stream()
            .collect(Collectors.toMap(BotChannelInstance::getId, Function.identity()));
        return groupRepository.findAllByOrderByNameAscIdAsc().stream()
            .map(group -> new BotGroupDTO(group.getId(), group.getName(), group.getDescription(),
                group.getTemplateThemeId(), group.getOneBotGroupId(), group.getQqOfficialGroupOpenid(),
                group.isEnabled(), memberRepository.countByGroupId(group.getId()),
                botRepository.findAllByGroup_IdOrderByPlatformAscIdAsc(group.getId()).stream()
                    .map(binding -> binding(binding, instances.get(binding.getBotInstanceId()))).toList(),
                group.getCreatedAt(), group.getUpdatedAt()))
            .toList();
    }

    @Override
    @Transactional
    public long create(BotGroupCreateDTO request) {
        topologyInvalidator.invalidateAfterCommit();
        groupRepository.lockTopology();
        BotGroup group = new BotGroup();
        group.setName(StrUtil.trim(request.name()));
        group.setDescription(trimToNull(request.description()));
        group.setEnabled(request.enabled());
        configureTheme(group, request.templateThemeId());
        configureConversation(group, request.oneBotGroupId());
        return groupRepository.save(group).getId();
    }

    @Override
    public BotGroupBindingPreviewDTO previewGroupUpdate(long id, BotGroupUpdateDTO request) {
        group(id);
        BotConnectionPlacementCoordinator coordinator =
            placementCoordinator == null ? null : placementCoordinator.getIfAvailable();
        return coordinator == null ? BotGroupBindingPreviewDTO.unchanged()
            : preview(coordinator.previewGroup(id, request.enabled()));
    }

    @Override
    @Transactional
    public void update(long id, BotGroupUpdateDTO request) {
        topologyInvalidator.invalidateAfterCommit();
        groupRepository.lockTopology();
        BotGroup group = group(id);
        BotConnectionPlacementCoordinator coordinator =
            placementCoordinator == null ? null : placementCoordinator.getIfAvailable();
        Plan plan =
            coordinator == null ? null : coordinator.prepareGroup(id, request.enabled(), request.confirmationToken());
        configureTheme(group, request.templateThemeId());
        group.setName(StrUtil.trim(request.name()));
        group.setDescription(trimToNull(request.description()));
        group.setEnabled(request.enabled());
        configureConversation(group, request.oneBotGroupId());
        groupRepository.save(group);
        if (plan != null && !plan.transfers().isEmpty())
            coordinator.approveGroup(plan, id);
    }

    @Override
    @Transactional
    public void delete(long id) {
        topologyInvalidator.invalidateAfterCommit();
        groupRepository.lockTopology();
        group(id);
        // 先锁定成员，再清理积分和订阅，避免业务写入跨过级联清理边界。
        memberRepository.lockIdsByGroupId(id);
        // 同步监听器与本次删除共享事务；任何业务模块清理失败都应整体回滚。
        events.publishEvent(new BotGroupDeletingEvent(id));
        pointTransactionRepository.deleteAllByGroupId(id);
        memberMergeRepository.deleteAllByGroupId(id);
        botRepository.deleteAllByGroup_Id(id);
        memberRepository.deleteAllByGroupId(id);
        memberRepository.flush();
        groupRepository.deleteById(id);
    }

    @Override
    public BotGroupBindingPreviewDTO previewBinding(long groupId, BotGroupBotSaveDTO request) {
        BotGroup group = group(groupId);
        BotChannelInstance instance = instanceRepository.findById(request.botInstanceId())
            .orElseThrow(() -> new BusinessException(BotManagementErrorCode.INSTANCE_NOT_FOUND));
        return preview(binding(group, instance, request));
    }

    @Override
    public BotGroupBindingPreviewDTO previewBindingUpdate(long groupId, long bindingId, BotGroupBotUpdateDTO request) {
        return preview(bindingUpdate(groupId, bindingId, request));
    }

    private BotGroupBindingPreviewDTO preview(BotGroupBot candidate) {
        BotConnectionPlacementCoordinator coordinator =
            placementCoordinator == null ? null : placementCoordinator.getIfAvailable();
        if (coordinator == null)
            return BotGroupBindingPreviewDTO.unchanged();
        return preview(coordinator.preview(candidate));
    }

    private BotGroupBindingPreviewDTO preview(Plan plan) {
        return new BotGroupBindingPreviewDTO(!plan.transfers().isEmpty(), plan.confirmationToken(), plan.moves());
    }

    private Plan preparePlacement(BotGroupBot candidate, String token) {
        BotConnectionPlacementCoordinator coordinator =
            placementCoordinator == null ? null : placementCoordinator.getIfAvailable();
        return coordinator == null ? null : coordinator.prepare(candidate, token);
    }

    private void approvePlacement(Plan plan, BotGroupBot binding) {
        if (plan != null && !plan.transfers().isEmpty()) {
            placementCoordinator.getObject().approve(plan, binding.getId());
        }
    }

    private BotGroupBot binding(BotGroup group, BotChannelInstance instance, BotGroupBotSaveDTO request) {
        long groupId = group.getId();
        BusinessAssert.isTrue(botRepository.findByGroup_IdAndBotInstanceId(groupId, instance.getId()).isEmpty(),
            BotManagementErrorCode.GROUP_BOT_ALREADY_BOUND);
        validateOfficialBinding(groupId, instance.getPlatform());
        BusinessAssert.isTrue(StrUtil.isNotBlank(group.getOneBotGroupId()),
            BotManagementErrorCode.GROUP_CONVERSATION_REQUIRED);
        BotGroupBot binding = new BotGroupBot();
        binding.setGroup(group);
        binding.setBotInstanceId(instance.getId());
        binding.setPlatform(instance.getPlatform().name());
        binding.setEnabled(request.enabled());
        return binding;
    }

    private void validateOfficialBinding(long groupId, BotPlatform platform) {
        if (platform == BotPlatform.QQ_OFFICIAL) {
            BusinessAssert.isFalse(botRepository.existsByGroup_IdAndPlatform(groupId, platform.name()),
                BotChannelErrorCode.MULTIPLE_OFFICIAL_INSTANCES_UNSUPPORTED);
        }
    }

    @Override
    @Transactional
    public void bindBot(long groupId, BotGroupBotSaveDTO request) {
        topologyInvalidator.invalidateAfterCommit();
        groupRepository.lockTopology();
        saveBinding(groupId, request);
    }

    /** 调用方持有拓扑锁，绑定保存后等待渠道激活或定时同步。 */
    private void saveBinding(long groupId, BotGroupBotSaveDTO request) {
        BotGroup group = group(groupId);
        BotChannelInstance instance = instanceRepository.findLockedById(request.botInstanceId())
            .orElseThrow(() -> new BusinessException(BotManagementErrorCode.INSTANCE_NOT_FOUND));
        BotGroupBot binding = binding(group, instance, request);
        Plan plan = preparePlacement(binding, request.confirmationToken());
        if (instance.getPlatform() == BotPlatform.QQ_OFFICIAL && group.getQqOfficialBotInstanceId() != null
            && !Objects.equals(group.getQqOfficialBotInstanceId(), instance.getId())) {
            clearOfficialIdentity(group);
        }
        botRepository.save(binding);
        approvePlacement(plan, binding);
    }

    @Override
    @Transactional
    public void unbindBot(long groupId, long bindingId) {
        topologyInvalidator.invalidateAfterCommit();
        groupRepository.lockTopology();
        BotGroup group = group(groupId);
        BotGroupBot binding = botRepository.findById(bindingId).filter(item -> item.getGroupId().equals(groupId))
            .orElseThrow(() -> new BusinessException(BotManagementErrorCode.GROUP_INSTANCE_BINDING_NOT_FOUND));
        if (BotPlatform.QQ_OFFICIAL.name().equals(binding.getPlatform())) {
            clearOfficialIdentity(group);
        }
        botRepository.delete(binding);
    }

    private void clearOfficialIdentity(BotGroup group) {
        group.clearOfficialConversation();
        memberRepository.clearOfficialIdentities(group.getId());
    }

    private BotGroupBot bindingUpdate(long groupId, long bindingId, BotGroupBotUpdateDTO request) {
        group(groupId);
        BotGroupBot existing = botRepository.findById(bindingId).filter(item -> item.getGroupId().equals(groupId))
            .orElseThrow(() -> new BusinessException(BotManagementErrorCode.GROUP_INSTANCE_BINDING_NOT_FOUND));
        // 比较当前与拟议拓扑时保持受管实体不变，避免比较过程触发脏检查写入。
        BotGroupBot candidate = new BotGroupBot();
        candidate.setId(existing.getId());
        candidate.setGroup(existing.getGroup());
        candidate.setBotInstanceId(existing.getBotInstanceId());
        candidate.setPlatform(existing.getPlatform());
        candidate.setEnabled(request.enabled());
        candidate.setReplyPriority(request.replyPriority());
        return candidate;
    }

    @Override
    @Transactional
    public void updateBot(long groupId, long bindingId, BotGroupBotUpdateDTO request) {
        topologyInvalidator.invalidateAfterCommit();
        groupRepository.lockTopology();
        BotGroupBot binding = bindingUpdate(groupId, bindingId, request);
        Plan plan = preparePlacement(binding, request.confirmationToken());
        botRepository.save(binding);
        approvePlacement(plan, binding);
    }

    @Override
    public List<BotGroupMemberDTO> members(long groupId) {
        group(groupId);
        return memberRepository.findAllByGroupIdOrderByIdAsc(groupId).stream()
            .map(member -> new BotGroupMemberDTO(member.getId(), member.getQqId(), member.getMemberOpenid(),
                member.getQqBoundAt(), member.isEnabled(), member.getPoints(), member.getTotalEarned(),
                member.getTotalSpent()))
            .toList();
    }

    @Override
    @Transactional
    public void updateMember(long groupId, long memberId, BotGroupMemberUpdateDTO request) {
        group(groupId);
        memberIdentities.lockForIdentityWrite(groupId);
        BotGroupMember member = memberRepository.findById(memberId).filter(item -> item.getGroupId().equals(groupId))
            .orElseThrow(() -> new BusinessException(BotManagementErrorCode.GROUP_MEMBER_NOT_FOUND));
        member.setEnabled(request.enabled());
        memberRepository.save(member);
    }

    @Override
    @Transactional
    public void deleteMember(long groupId, long memberId) {
        memberIdentities.lockForIdentityWrite(groupId);
        BotGroupMember member = memberRepository.findByIdAndGroupId(memberId, groupId)
            .orElseThrow(() -> new BusinessException(BotManagementErrorCode.GROUP_MEMBER_NOT_FOUND));
        events.publishEvent(new BotGroupMemberDeletingEvent(groupId, memberId));
        pointTransactionRepository.deleteAllByGroupIdAndMemberId(groupId, memberId);
        memberMergeRepository.deleteAliases(groupId, memberId);
        memberRepository.delete(member);
    }

    @Override
    public void updateMemberPoints(long groupId, long memberId, BotGroupMemberPointsUpdateDTO request) {
        // 账户服务自行开启短事务，确保事务提交后才退出其 RDT 锁作用域。
        group(groupId);
        pointAccountService.adjust(groupId, memberId, request.points(),
            "ADMIN_ADJUSTMENT:" + groupId + ":" + memberId + ":" + UUID.randomUUID(), "后台管理员调整成员积分");
    }

    private BotGroupDTO.BotBindingDTO binding(BotGroupBot binding, BotChannelInstance instance) {
        BotChannelSnapshot snapshot = channelSnapshot(instance).orElse(null);
        return new BotGroupDTO.BotBindingDTO(binding.getId(), binding.getBotInstanceId(),
            ObjUtil.isNull(instance) ? "-" : instance.getInstanceId(),
            ObjUtil.isNull(instance) ? "-" : instance.getDisplayName(), binding.getPlatform(), binding.isEnabled(),
            binding.getReplyPriority(), ObjUtil.isNull(snapshot) ? null : snapshot.status(),
            ObjUtil.isNull(snapshot) ? null : snapshot.statusChangedAt(),
            ObjUtil.isNull(snapshot) ? null : snapshot.lastError());
    }

    private Optional<BotChannelSnapshot> channelSnapshot(BotChannelInstance instance) {
        if (ObjUtil.isNull(instance) || ObjUtil.isNull(channelRegistry)) {
            return Optional.empty();
        }
        BotChannelKey key = new BotChannelKey(instance.getPlatform(), instance.getBotAccountId());
        ClusterBotRuntime cluster = clusterProvider == null ? null : clusterProvider.getIfAvailable();
        return ObjUtil.isNull(cluster) ? channelRegistry.find(key) : cluster.snapshot(key);
    }

    @Override
    @Transactional
    public void handleMemberJoined(BotPlatform platform, String botAccountId, String scopeKey,
        BotDiscoveredMember member) {
        if (platform != BotPlatform.ONEBOT || member == null
            || StrUtil.hasBlank(botAccountId, scopeKey, member.platformUserId())) {
            return;
        }
        instanceRepository.findByPlatformAndBotAccountId(platform, StrUtil.trim(botAccountId))
            .filter(BotChannelInstance::isEnabled)
            .flatMap(instance -> activeGroupBinding(instance, StrUtil.trim(scopeKey)))
            .ifPresent(binding -> memberSync.memberJoined(binding.getGroupId(), StrUtil.trim(member.platformUserId())));
    }

    @Override
    @Transactional
    public void handleMemberLeft(BotPlatform platform, String botAccountId, String scopeKey, String platformUserId) {
        if (platform != BotPlatform.ONEBOT || StrUtil.hasBlank(botAccountId, scopeKey, platformUserId)) {
            return;
        }
        instanceRepository.findByPlatformAndBotAccountId(platform, StrUtil.trim(botAccountId))
            .filter(BotChannelInstance::isEnabled)
            .flatMap(instance -> activeGroupBinding(instance, StrUtil.trim(scopeKey)))
            .ifPresent(binding -> memberSync.remove(binding.getGroupId(), StrUtil.trim(platformUserId)));
    }

    private Optional<BotGroupBot> activeGroupBinding(BotChannelInstance instance, String scopeKey) {
        return groupRepository.findIdByOneBotGroupId(scopeKey).flatMap(groupRepository::lockMemberIdentities)
            .filter(group -> group.isEnabled() && scopeKey.equals(group.getOneBotGroupId()))
            .flatMap(group -> botRepository.findByGroup_IdAndBotInstanceId(group.getId(), instance.getId()))
            .filter(binding -> binding.isEnabled() && BotPlatform.ONEBOT.name().equals(binding.getPlatform()));
    }

    private void configureConversation(BotGroup group, String groupId) {
        String qqGroupNumber = trimToNull(groupId);
        if (qqGroupNumber != null) {
            BusinessAssert.isTrue(qqGroupNumber.matches("[1-9][0-9]*") && NumberUtil.isLong(qqGroupNumber),
                BotManagementErrorCode.GROUP_NUMBER_INVALID);
        }
        if (!Objects.equals(group.getOneBotGroupId(), qqGroupNumber)) {
            requireUnboundConversation(group, BotPlatform.ONEBOT);
            requireUnboundConversation(group, BotPlatform.QQ_OFFICIAL);
            if (qqGroupNumber != null) {
                BusinessAssert.isTrue(groupRepository.findByOneBotGroupId(qqGroupNumber).isEmpty(),
                    BotManagementErrorCode.GROUP_SCOPE_ALREADY_BOUND);
            }
            group.setOneBotGroupId(qqGroupNumber);
        }
    }

    private void configureTheme(BotGroup group, long themeId) {
        BusinessAssert.isTrue(templateThemeRepository.existsById(themeId),
            BotManagementErrorCode.TEMPLATE_THEME_NOT_FOUND);
        group.setTemplateThemeId(themeId);
    }

    private void requireUnboundConversation(BotGroup group, BotPlatform platform) {
        if (group.getId() != null) {
            BusinessAssert.isFalse(botRepository.existsByGroup_IdAndPlatform(group.getId(), platform.name()),
                BotManagementErrorCode.GROUP_CONVERSATION_IN_USE);
        }
    }

    private BotGroup group(long id) {
        return groupRepository.findById(id)
            .orElseThrow(() -> new BusinessException(BotManagementErrorCode.GROUP_NOT_FOUND));
    }

    private String trimToNull(String value) {
        return StrUtil.blankToDefault(StrUtil.trim(value), null);
    }
}
