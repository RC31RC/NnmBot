package com.nnm.bot.admin.service.bot.group.impl;

import cn.hutool.core.util.NumberUtil;
import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.util.StrUtil;
import com.nnm.bot.admin.constant.bot.BotManagementErrorCode;
import com.nnm.bot.admin.pojo.dto.bot.group.BotGroupBindingPreviewDTO;
import com.nnm.bot.admin.pojo.dto.bot.group.BotGroupBotSaveDTO;
import com.nnm.bot.admin.pojo.dto.bot.group.BotGroupBotUpdateDTO;
import com.nnm.bot.admin.pojo.dto.bot.group.BotGroupCreateDTO;
import com.nnm.bot.admin.pojo.dto.bot.group.BotGroupDTO;
import com.nnm.bot.admin.pojo.dto.bot.group.BotGroupMemberDTO;
import com.nnm.bot.admin.pojo.dto.bot.group.BotGroupMemberPointsUpdateDTO;
import com.nnm.bot.admin.pojo.dto.bot.group.BotGroupMemberUpdateDTO;
import com.nnm.bot.admin.pojo.dto.bot.group.BotGroupUpdateDTO;
import com.nnm.bot.admin.pojo.entity.bot.channel.BotChannelInstance;
import com.nnm.bot.admin.repository.bot.channel.BotChannelInstanceRepository;
import com.nnm.bot.admin.repository.bot.command.BotTemplateThemeRepository;
import com.nnm.bot.admin.service.bot.group.BotGroupManagementService;
import com.nnm.bot.admin.service.bot.group.BotGroupMemberSyncService;
import com.nnm.bot.common.error.BusinessException;
import com.nnm.bot.common.validation.BusinessAssert;
import com.nnm.bot.core.channel.constant.BotChannelErrorCode;
import com.nnm.bot.core.channel.constant.BotChannelCapability;
import com.nnm.bot.core.channel.constant.BotPlatform;
import com.nnm.bot.core.channel.model.BotChannelKey;
import com.nnm.bot.core.channel.model.BotChannelSnapshot;
import com.nnm.bot.core.channel.model.BotDiscoveredMember;
import com.nnm.bot.core.channel.registry.BotChannelRegistry;
import com.nnm.bot.core.channel.runtime.BotConnectionPlacementCoordinator.Plan;
import com.nnm.bot.core.channel.runtime.BotConnectionPlacementCoordinator;
import com.nnm.bot.core.channel.runtime.ClusterBotRuntime;
import com.nnm.bot.core.channel.topology.BotTopologyInvalidator;
import com.nnm.bot.core.group.domain.BotGroup;
import com.nnm.bot.core.group.domain.BotGroupBot;
import com.nnm.bot.core.group.domain.BotGroupMember;
import com.nnm.bot.core.group.service.BotGroupBindingService;
import com.nnm.bot.core.group.service.BotGroupMemberIdentityResolver;
import com.nnm.bot.core.group.service.BotGroupMemberService;
import com.nnm.bot.core.group.service.BotGroupService;
import com.nnm.bot.core.group.service.PointAccountService;
import jakarta.annotation.Resource;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 维护一个真实群聊的渠道标识，并分别授权各机器人实例提供服务。
 */
@Service
public class BotGroupManagementServiceImpl implements BotGroupManagementService {

    /** 保存逻辑群配置并以真实群号定位激活目标。 */
    @Resource
    private BotGroupService botGroupService;
    /** 维护逻辑群到授权机器人实例的绑定。 */
    @Resource
    private BotGroupBindingService botGroupBindingService;
    /** 查找和维护逻辑群下的成员资料。 */
    @Resource
    private BotGroupMemberService botGroupMemberService;
    /** 处理成员身份变更涉及的积分账户。 */
    @Resource
    private PointAccountService pointAccountService;
    /** 平台成员名单的写入与离群清理。 */
    @Resource
    private BotGroupMemberSyncService botGroupMemberSyncService;
    /** 读取逻辑群成员与渠道账号之间的身份关系。 */
    @Resource
    private BotGroupMemberIdentityResolver botGroupMemberIdentityResolver;
    /** 读取待绑定实例的渠道、账号及启用状态。 */
    @Resource
    private BotChannelInstanceRepository botChannelInstanceRepository;
    /** 提供当前进程的机器人连接状态。 */
    @Resource
    private BotChannelRegistry botChannelRegistry;
    /** 取得集群内实例运行状态及所有权。 */
    @Resource
    private ObjectProvider<ClusterBotRuntime> clusterBotRuntimeProvider;
    /** 在绑定变更后更新实例的连接分配。 */
    @Resource
    private ObjectProvider<BotConnectionPlacementCoordinator> botConnectionPlacementCoordinatorProvider;
    /** 在数据提交后使各实例重读群组路由拓扑。 */
    @Resource
    private BotTopologyInvalidator botTopologyInvalidator;
    /** 校验逻辑群选择的图片主题仍可用。 */
    @Resource
    private BotTemplateThemeRepository botTemplateThemeRepository;

    /**
     * list机器人业务群管理。
     *
     * @return 匹配到的机器人业务群DTO列表
     */
    @Override
    public List<BotGroupDTO> list() {
        Map<Long, BotChannelInstance> instances = botChannelInstanceRepository.findAll().stream()
            .collect(Collectors.toMap(BotChannelInstance::getId, Function.identity()));
        Map<Long, Long> memberCounts = botGroupMemberService.countMembersByGroup();
        Map<Long, List<BotGroupBot>> bindings = botGroupBindingService.bindingsByGroup();
        return botGroupService.groupsByName().stream()
            .map(group -> new BotGroupDTO(group.getId(), group.getName(), group.getDescription(),
                group.getTemplateThemeId(), group.getOneBotGroupId(), group.getQqOfficialGroupOpenid(),
                group.isEnabled(), memberCounts.getOrDefault(group.getId(), 0L),
                bindings.getOrDefault(group.getId(), List.of()).stream()
                    .map(binding -> binding(binding, instances.get(binding.getBotInstanceId()))).toList(),
                group.getCreatedAt(), group.getUpdatedAt()))
            .toList();
    }

    /**
     * 创建机器人业务群管理。
     *
     * @param botGroupCreate 机器人业务群创建
     * @return 创建
     */
    @Override
    @Transactional
    public long create(BotGroupCreateDTO botGroupCreate) {
        lockTemplateTheme(botGroupCreate.templateThemeId());
        botTopologyInvalidator.invalidateAfterCommit();
        botGroupService.lockTopology();
        BotGroup group = new BotGroup();
        group.setName(StrUtil.trim(botGroupCreate.name()));
        group.setDescription(trimToNull(botGroupCreate.description()));
        group.setEnabled(botGroupCreate.enabled());
        group.setTemplateThemeId(botGroupCreate.templateThemeId());
        configureConversation(group, botGroupCreate.oneBotGroupId());
        return botGroupService.saveGroup(group).getId();
    }

    /**
     * 预览组更新。
     *
     * @param id 目标机器人业务群管理的标识
     * @param botGroupUpdate 机器人业务群更新
     * @return 机器人业务群绑定预览
     */
    @Override
    public BotGroupBindingPreviewDTO previewGroupUpdate(long id, BotGroupUpdateDTO botGroupUpdate) {
        group(id);
        BotConnectionPlacementCoordinator coordinator = botConnectionPlacementCoordinatorProvider == null ? null
            : botConnectionPlacementCoordinatorProvider.getIfAvailable();
        return coordinator == null ? BotGroupBindingPreviewDTO.unchanged()
            : preview(coordinator.previewGroup(id, botGroupUpdate.enabled()));
    }

    /**
     * 更新机器人业务群管理。
     *
     * @param id 目标机器人业务群管理的标识
     * @param botGroupUpdateDTO 业务输入中的机器人业务群更新
     */
    @Override
    @Transactional
    public void update(long id, BotGroupUpdateDTO botGroupUpdateDTO) {
        lockTemplateTheme(botGroupUpdateDTO.templateThemeId());
        botTopologyInvalidator.invalidateAfterCommit();
        botGroupService.lockTopology();
        BotGroup group = group(id);
        BotConnectionPlacementCoordinator coordinator = botConnectionPlacementCoordinatorProvider == null ? null
            : botConnectionPlacementCoordinatorProvider.getIfAvailable();
        Plan plan = coordinator == null ? null
            : coordinator.prepareGroup(id, botGroupUpdateDTO.enabled(), botGroupUpdateDTO.confirmationToken());
        group.setTemplateThemeId(botGroupUpdateDTO.templateThemeId());
        group.setName(StrUtil.trim(botGroupUpdateDTO.name()));
        group.setDescription(trimToNull(botGroupUpdateDTO.description()));
        group.setEnabled(botGroupUpdateDTO.enabled());
        configureConversation(group, botGroupUpdateDTO.oneBotGroupId());
        botGroupService.saveGroup(group);
        if (plan != null && !plan.transfers().isEmpty())
            coordinator.approveGroup(plan, id);
    }

    /**
     * 删除机器人业务群管理。
     *
     * @param id 目标机器人业务群管理的标识
     */
    @Override
    @Transactional
    public void delete(long id) {
        botTopologyInvalidator.invalidateAfterCommit();
        botGroupService.lockTopology();
        group(id);
        botGroupService.deleteGroup(id);
    }

    /**
     * 预览绑定。
     *
     * @param groupId 群组标识
     * @param botGroupBotSave 机器人业务群机器人保存
     * @return 机器人业务群绑定预览
     */
    @Override
    public BotGroupBindingPreviewDTO previewBinding(long groupId, BotGroupBotSaveDTO botGroupBotSave) {
        BotGroup group = group(groupId);
        BotChannelInstance instance = botChannelInstanceRepository.findById(botGroupBotSave.botInstanceId())
            .orElseThrow(() -> new BusinessException(BotManagementErrorCode.INSTANCE_NOT_FOUND));
        return preview(binding(group, instance, botGroupBotSave));
    }

    /**
     * 预览绑定更新。
     *
     * @param groupId 群组标识
     * @param bindingId 绑定标识
     * @param botGroupBotUpdate 机器人业务群机器人更新
     * @return 机器人业务群绑定预览
     */
    @Override
    public BotGroupBindingPreviewDTO previewBindingUpdate(long groupId, long bindingId,
        BotGroupBotUpdateDTO botGroupBotUpdate) {
        return preview(bindingUpdate(groupId, bindingId, botGroupBotUpdate));
    }

    /**
     * 预览机器人业务群绑定预览。
     *
     * @param candidate 候选
     * @return 机器人业务群绑定预览
     */
    private BotGroupBindingPreviewDTO preview(BotGroupBot candidate) {
        BotConnectionPlacementCoordinator coordinator = botConnectionPlacementCoordinatorProvider == null ? null
            : botConnectionPlacementCoordinatorProvider.getIfAvailable();
        if (coordinator == null)
            return BotGroupBindingPreviewDTO.unchanged();
        return preview(coordinator.preview(candidate));
    }

    /**
     * 预览机器人业务群绑定预览。
     *
     * @param plan 方案
     * @return 机器人业务群绑定预览
     */
    private BotGroupBindingPreviewDTO preview(Plan plan) {
        return new BotGroupBindingPreviewDTO(!plan.transfers().isEmpty(), plan.confirmationToken(), plan.moves());
    }

    /**
     * 根据群组绑定变更准备机器人连接放置计划。
     *
     * @param candidate 候选
     * @param token 令牌
     * @return 方案
     */
    private Plan preparePlacement(BotGroupBot candidate, String token) {
        BotConnectionPlacementCoordinator coordinator = botConnectionPlacementCoordinatorProvider == null ? null
            : botConnectionPlacementCoordinatorProvider.getIfAvailable();
        return coordinator == null ? null : coordinator.prepare(candidate, token);
    }

    /**
     * 校验预览确认后批准执行机器人放置计划。
     *
     * @param plan 方案
     * @param binding 绑定
     */
    private void approvePlacement(Plan plan, BotGroupBot binding) {
        if (plan != null && !plan.transfers().isEmpty()) {
            botConnectionPlacementCoordinatorProvider.getObject().approve(plan, binding.getId());
        }
    }

    /**
     * 返回绑定。
     *
     * @param group 组
     * @param instance 实例
     * @param botGroupBotSaveDTO 业务输入中的机器人业务群机器人保存
     * @return 机器人业务群机器人
     */
    private BotGroupBot binding(BotGroup group, BotChannelInstance instance, BotGroupBotSaveDTO botGroupBotSaveDTO) {
        long groupId = group.getId();
        BusinessAssert.isTrue(botGroupBindingService.findInstanceBinding(groupId, instance.getId()).isEmpty(),
            BotManagementErrorCode.GROUP_BOT_ALREADY_BOUND);
        validateOfficialBinding(groupId, instance.getPlatform());
        BusinessAssert.isTrue(StrUtil.isNotBlank(group.getOneBotGroupId()),
            BotManagementErrorCode.GROUP_CONVERSATION_REQUIRED);
        BotGroupBot binding = new BotGroupBot();
        binding.setGroup(group);
        binding.setBotInstanceId(instance.getId());
        binding.setPlatform(instance.getPlatform().name());
        binding.setEnabled(botGroupBotSaveDTO.enabled());
        return binding;
    }

    /**
     * 校验 QQ 官方机器人绑定的 AppID 与群 OpenID 对应关系。
     *
     * @param groupId 群组标识
     * @param platform 平台
     */
    private void validateOfficialBinding(long groupId, BotPlatform platform) {
        if (platform == BotPlatform.QQ_OFFICIAL) {
            BusinessAssert.isFalse(botGroupBindingService.usesPlatform(groupId, platform.name()),
                BotChannelErrorCode.MULTIPLE_OFFICIAL_INSTANCES_UNSUPPORTED);
        }
    }

    /**
     * 绑定机器人。
     *
     * @param groupId 群组标识
     * @param botGroupBotSaveDTO 业务输入中的机器人业务群机器人保存
     */
    @Override
    @Transactional
    public void bindBot(long groupId, BotGroupBotSaveDTO botGroupBotSaveDTO) {
        botTopologyInvalidator.invalidateAfterCommit();
        botGroupService.lockTopology();
        saveBinding(groupId, botGroupBotSaveDTO);
    }

    /** 调用方持有拓扑锁，绑定保存后等待渠道激活或定时同步。 */
    private void saveBinding(long groupId, BotGroupBotSaveDTO botGroupBotSaveDTO) {
        BotGroup group = group(groupId);
        BotChannelInstance instance = botChannelInstanceRepository.findLockedById(botGroupBotSaveDTO.botInstanceId())
            .orElseThrow(() -> new BusinessException(BotManagementErrorCode.INSTANCE_NOT_FOUND));
        BotGroupBot binding = binding(group, instance, botGroupBotSaveDTO);
        Plan plan = preparePlacement(binding, botGroupBotSaveDTO.confirmationToken());
        if (instance.getPlatform() == BotPlatform.QQ_OFFICIAL && group.getQqOfficialBotInstanceId() != null
            && !Objects.equals(group.getQqOfficialBotInstanceId(), instance.getId())) {
            clearOfficialIdentity(group);
        }
        botGroupBindingService.saveBinding(binding);
        approvePlacement(plan, binding);
    }

    /**
     * 解除绑定机器人。
     *
     * @param groupId 群组标识
     * @param bindingId 绑定标识
     */
    @Override
    @Transactional
    public void unbindBot(long groupId, long bindingId) {
        botTopologyInvalidator.invalidateAfterCommit();
        botGroupService.lockTopology();
        BotGroup group = group(groupId);
        BotGroupBot binding =
            botGroupBindingService.findBinding(bindingId).filter(item -> item.getGroupId().equals(groupId))
                .orElseThrow(() -> new BusinessException(BotManagementErrorCode.GROUP_INSTANCE_BINDING_NOT_FOUND));
        if (BotPlatform.QQ_OFFICIAL.name().equals(binding.getPlatform())) {
            clearOfficialIdentity(group);
        }
        botGroupBindingService.removeBinding(binding);
    }

    /**
     * 清除官方身份。
     *
     * @param group 组
     */
    private void clearOfficialIdentity(BotGroup group) {
        group.clearOfficialConversation();
        botGroupMemberService.clearOfficialIdentities(group.getId());
    }

    /**
     * 返回绑定更新。
     *
     * @param groupId 群组标识
     * @param bindingId 绑定标识
     * @param botGroupBotUpdateDTO 业务输入中的机器人业务群机器人更新
     * @return 机器人业务群机器人
     */
    private BotGroupBot bindingUpdate(long groupId, long bindingId, BotGroupBotUpdateDTO botGroupBotUpdateDTO) {
        group(groupId);
        BotGroupBot existing =
            botGroupBindingService.findBinding(bindingId).filter(item -> item.getGroupId().equals(groupId))
                .orElseThrow(() -> new BusinessException(BotManagementErrorCode.GROUP_INSTANCE_BINDING_NOT_FOUND));
        // 比较当前与拟议拓扑时保持受管实体不变，避免比较过程触发脏检查写入。
        BotGroupBot candidate = new BotGroupBot();
        candidate.setId(existing.getId());
        candidate.setGroup(existing.getGroup());
        candidate.setBotInstanceId(existing.getBotInstanceId());
        candidate.setPlatform(existing.getPlatform());
        candidate.setEnabled(botGroupBotUpdateDTO.enabled());
        candidate.setReplyPriority(botGroupBotUpdateDTO.replyPriority());
        return candidate;
    }

    /**
     * 更新机器人。
     *
     * @param groupId 群组标识
     * @param bindingId 绑定标识
     * @param botGroupBotUpdateDTO 业务输入中的机器人业务群机器人更新
     */
    @Override
    @Transactional
    public void updateBot(long groupId, long bindingId, BotGroupBotUpdateDTO botGroupBotUpdateDTO) {
        botTopologyInvalidator.invalidateAfterCommit();
        botGroupService.lockTopology();
        BotGroupBot binding = bindingUpdate(groupId, bindingId, botGroupBotUpdateDTO);
        Plan plan = preparePlacement(binding, botGroupBotUpdateDTO.confirmationToken());
        botGroupBindingService.saveBinding(binding);
        approvePlacement(plan, binding);
    }

    /**
     * 查询指定机器人群组在各渠道的成员信息。
     *
     * @param groupId 群组标识
     * @return 匹配到的机器人业务群成员DTO列表
     */
    @Override
    public List<BotGroupMemberDTO> members(long groupId) {
        group(groupId);
        return botGroupMemberService.membersOfGroup(groupId).stream()
            .map(member -> new BotGroupMemberDTO(member.getId(), member.getQqId(), member.getMemberOpenid(),
                member.getQqBoundAt(), member.isEnabled(), member.getPoints(), member.getTotalEarned(),
                member.getTotalSpent()))
            .toList();
    }

    /**
     * 更新成员。
     *
     * @param groupId 群组标识
     * @param memberId 群成员标识
     * @param botGroupMemberUpdate 机器人业务群成员更新
     */
    @Override
    @Transactional
    public void updateMember(long groupId, long memberId, BotGroupMemberUpdateDTO botGroupMemberUpdate) {
        group(groupId);
        botGroupMemberIdentityResolver.lockForIdentityWrite(groupId);
        BotGroupMember member =
            botGroupMemberService.findMember(memberId).filter(item -> item.getGroupId().equals(groupId))
                .orElseThrow(() -> new BusinessException(BotManagementErrorCode.GROUP_MEMBER_NOT_FOUND));
        member.setEnabled(botGroupMemberUpdate.enabled());
        botGroupMemberService.saveMember(member);
    }

    /**
     * 删除成员。
     *
     * @param groupId 群组标识
     * @param memberId 群成员标识
     */
    @Override
    @Transactional
    public void deleteMember(long groupId, long memberId) {
        botGroupMemberIdentityResolver.lockForIdentityWrite(groupId);
        BotGroupMember member = botGroupMemberService.lockMember(memberId, groupId)
            .orElseThrow(() -> new BusinessException(BotManagementErrorCode.GROUP_MEMBER_NOT_FOUND));
        botGroupMemberService.deleteMember(member);
    }

    /**
     * 更新成员积分。
     *
     * @param groupId 群组标识
     * @param memberId 群成员标识
     * @param botGroupMemberPointsUpdate 机器人业务群成员积分更新
     */
    @Override
    public void updateMemberPoints(long groupId, long memberId,
        BotGroupMemberPointsUpdateDTO botGroupMemberPointsUpdate) {
        // 账户服务自行开启短事务，确保事务提交后才退出其 RDT 锁作用域。
        group(groupId);
        pointAccountService.adjust(groupId, memberId, botGroupMemberPointsUpdate.points(),
            "ADMIN_ADJUSTMENT:" + groupId + ":" + memberId + ":" + UUID.randomUUID());
    }

    /**
     * 返回绑定。
     *
     * @param binding 绑定
     * @param instance 实例
     * @return 机器人绑定
     */
    private BotGroupDTO.BotBindingDTO binding(BotGroupBot binding, BotChannelInstance instance) {
        BotChannelSnapshot botChannelSnapshot = channelSnapshot(instance).orElse(null);
        boolean canMentionAll = instance != null && instance.isEnabled() && binding.isEnabled()
            && instance.getPlatform().capabilities().contains(BotChannelCapability.GROUP_MENTION_ALL);
        return new BotGroupDTO.BotBindingDTO(binding.getId(), binding.getBotInstanceId(),
            ObjUtil.isNull(instance) ? "-" : instance.getInstanceId(),
            ObjUtil.isNull(instance) ? "-" : instance.getDisplayName(), binding.getPlatform(), binding.isEnabled(),
            canMentionAll, binding.getReplyPriority(),
            ObjUtil.isNull(botChannelSnapshot) ? null : botChannelSnapshot.status(),
            ObjUtil.isNull(botChannelSnapshot) ? null : botChannelSnapshot.statusChangedAt(),
            ObjUtil.isNull(botChannelSnapshot) ? null : botChannelSnapshot.lastError());
    }

    /**
     * 返回渠道快照。
     *
     * @param instance 实例
     * @return 匹配到的结果，找不到时为空
     */
    private Optional<BotChannelSnapshot> channelSnapshot(BotChannelInstance instance) {
        if (ObjUtil.isNull(instance) || ObjUtil.isNull(botChannelRegistry)) {
            return Optional.empty();
        }
        BotChannelKey key = new BotChannelKey(instance.getPlatform(), instance.getBotAccountId());
        ClusterBotRuntime cluster =
            clusterBotRuntimeProvider == null ? null : clusterBotRuntimeProvider.getIfAvailable();
        return ObjUtil.isNull(cluster) ? botChannelRegistry.find(key) : cluster.snapshot(key);
    }

    /**
     * 处理成员已加入。
     *
     * @param platform 平台
     * @param botAccountId 机器人账号标识
     * @param scopeKey 作用域键
     * @param member 成员
     */
    @Override
    @Transactional
    public void handleMemberJoined(BotPlatform platform, String botAccountId, String scopeKey,
        BotDiscoveredMember member) {
        if (platform != BotPlatform.ONEBOT || member == null
            || StrUtil.hasBlank(botAccountId, scopeKey, member.platformUserId())) {
            return;
        }
        botChannelInstanceRepository.findByPlatformAndBotAccountId(platform, StrUtil.trim(botAccountId))
            .filter(BotChannelInstance::isEnabled)
            .flatMap(instance -> activeGroupBinding(instance, StrUtil.trim(scopeKey)))
            .ifPresent(binding -> botGroupMemberSyncService.memberJoined(binding.getGroupId(),
                StrUtil.trim(member.platformUserId())));
    }

    /**
     * 处理成员退出。
     *
     * @param platform 平台
     * @param botAccountId 机器人账号标识
     * @param scopeKey 作用域键
     * @param platformUserId 平台用户标识
     */
    @Override
    @Transactional
    public void handleMemberLeft(BotPlatform platform, String botAccountId, String scopeKey, String platformUserId) {
        if (platform != BotPlatform.ONEBOT || StrUtil.hasBlank(botAccountId, scopeKey, platformUserId)) {
            return;
        }
        botChannelInstanceRepository.findByPlatformAndBotAccountId(platform, StrUtil.trim(botAccountId))
            .filter(BotChannelInstance::isEnabled)
            .flatMap(instance -> activeGroupBinding(instance, StrUtil.trim(scopeKey)))
            .ifPresent(binding -> botGroupMemberSyncService.remove(binding.getGroupId(), StrUtil.trim(platformUserId)));
    }

    /**
     * 返回有效群组绑定。
     *
     * @param instance 实例
     * @param scopeKey 作用域键
     * @return 匹配到的结果，找不到时为空
     */
    private Optional<BotGroupBot> activeGroupBinding(BotChannelInstance instance, String scopeKey) {
        return botGroupService.lockByOneBotGroupId(scopeKey)
            .filter(group -> group.isEnabled() && scopeKey.equals(group.getOneBotGroupId()))
            .flatMap(group -> botGroupBindingService.findInstanceBinding(group.getId(), instance.getId()))
            .filter(binding -> binding.isEnabled() && BotPlatform.ONEBOT.name().equals(binding.getPlatform()));
    }

    /**
     * 更新指定会话的机器人群组配置。
     *
     * @param group 组
     * @param groupId 群组标识
     */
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
                BusinessAssert.isTrue(botGroupService.findByOneBotGroupId(qqGroupNumber).isEmpty(),
                    BotManagementErrorCode.GROUP_SCOPE_ALREADY_BOUND);
            }
            group.setOneBotGroupId(qqGroupNumber);
        }
    }

    /** 在群组拓扑写锁之前锁定目标主题，与删除主题使用相同的加锁顺序。 */
    private void lockTemplateTheme(long themeId) {
        BusinessAssert.isTrue(botTemplateThemeRepository.lockById(themeId).isPresent(),
            BotManagementErrorCode.TEMPLATE_THEME_NOT_FOUND);
    }

    /**
     * 确认待绑定的渠道会话尚未归属其他群组。
     *
     * @param group 组
     * @param platform 平台
     */
    private void requireUnboundConversation(BotGroup group, BotPlatform platform) {
        if (group.getId() != null) {
            BusinessAssert.isFalse(botGroupBindingService.usesPlatform(group.getId(), platform.name()),
                BotManagementErrorCode.GROUP_CONVERSATION_IN_USE);
        }
    }

    /**
     * 返回组。
     *
     * @param id 目标机器人业务群管理的标识
     * @return 机器人业务群
     */
    private BotGroup group(long id) {
        return botGroupService.findGroup(id)
            .orElseThrow(() -> new BusinessException(BotManagementErrorCode.GROUP_NOT_FOUND));
    }

    /**
     * 去除边界空白到空值。
     *
     * @param value 本次操作接收的值
     * @return 将空白值修剪并归一为空值文本
     */
    private String trimToNull(String value) {
        return StrUtil.blankToDefault(StrUtil.trim(value), null);
    }
}
