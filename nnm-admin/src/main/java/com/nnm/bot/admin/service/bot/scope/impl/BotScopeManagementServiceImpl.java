package com.nnm.bot.admin.service.bot.scope.impl;

import cn.hutool.core.util.BooleanUtil;
import cn.hutool.core.text.CharSequenceUtil;

import com.nnm.bot.admin.constant.bot.BotManagementErrorCode;
import com.nnm.bot.admin.pojo.entity.system.SysUser;
import cn.hutool.core.util.ObjUtil;

import com.nnm.bot.admin.pojo.entity.bot.channel.BotChannelInstance;
import com.nnm.bot.admin.pojo.entity.bot.scope.BotScope;
import com.nnm.bot.admin.pojo.entity.bot.scope.BotScopeMember;
import com.nnm.bot.admin.pojo.dto.bot.scope.BotScopeCreateDTO;
import com.nnm.bot.admin.pojo.dto.bot.scope.BotScopeDTO;
import com.nnm.bot.admin.pojo.dto.bot.scope.BotScopeMemberDTO;
import com.nnm.bot.admin.pojo.dto.bot.scope.BotScopeMemberUpdateDTO;
import com.nnm.bot.admin.pojo.dto.bot.scope.BotScopeUpdateDTO;
import com.nnm.bot.admin.pojo.dto.bot.scope.BotScopeDiscoveryDTO;
import com.nnm.bot.admin.pojo.dto.bot.scope.BotScopeDiscoveryMemberDTO;
import com.nnm.bot.admin.pojo.dto.bot.scope.BotScopeDiscoveryScopeDTO;
import com.nnm.bot.admin.repository.bot.channel.BotChannelInstanceRepository;
import com.nnm.bot.admin.repository.bot.scope.BotScopeMemberRepository;
import com.nnm.bot.admin.repository.bot.scope.BotScopeRepository;
import com.nnm.bot.admin.service.bot.scope.BotScopeManagementService;
import com.nnm.bot.core.channel.port.BotChannelInstanceProvider;
import com.nnm.bot.core.channel.model.BotChannelInstanceRecord;
import com.nnm.bot.core.channel.registry.BotChannelRegistry;
import com.nnm.bot.core.channel.model.BotChannelSnapshot;
import com.nnm.bot.core.channel.runtime.BotScopeDiscoveryRouter;
import com.nnm.bot.core.channel.model.BotScopeDiscoveryResult;
import com.nnm.bot.core.channel.model.BotChannelKey;
import com.nnm.bot.core.channel.constant.BotPlatform;
import com.nnm.bot.admin.repository.system.SysUserRepository;
import com.nnm.bot.common.error.BusinessException;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/** 管理人工确认的机器人作用域及其平台成员资料。 */
@Service
public class BotScopeManagementServiceImpl implements BotScopeManagementService {

    @Resource
    private BotScopeRepository scopeRepository;
    @Resource
    private BotScopeMemberRepository memberRepository;
    @Resource
    private BotChannelInstanceRepository instanceRepository;
    @Resource
    private BotChannelInstanceProvider instanceProvider;
    @Resource
    private BotScopeDiscoveryRouter discoveryRouter;
    @Resource
    private BotChannelRegistry channelRegistry;
    @Resource
    private SysUserRepository userRepository;

    /**
     * 返回符合当前条件的发现集合。
     *
     * @return 匹配到的机器人作用域发现DTO列表
     */
    @Override
    public List<BotScopeDiscoveryDTO> discover() {
        Map<String, BotChannelInstanceRecord> records = instanceProvider.findAll().stream()
            .collect(Collectors.toMap(BotChannelInstanceRecord::instanceId, Function.identity()));
        return instanceRepository.findAllByOrderByPlatformAscInstanceIdAsc().stream()
            .map(instance -> discovery(instance, records.get(instance.getInstanceId()))).toList();
    }

    /**
     * 返回符合当前条件的作用域集合。
     *
     * @return 匹配到的机器人作用域DTO列表
     */
    @Override
    public List<BotScopeDTO> scopes() {
        return scopeRepository.findAllByOrderByPlatformAscScopeTypeAscScopeKeyAsc().stream().map(this::toItem).toList();
    }

    /**
     * 创建机器人作用域管理。
     *
     * @param botScopeCreate 机器人作用域创建
     * @return 创建
     */
    @Override
    @Transactional
    public long create(BotScopeCreateDTO botScopeCreate) {
        BotChannelInstance instance = instanceRepository.findById(botScopeCreate.botInstanceId())
            .orElseThrow(() -> new BusinessException(BotManagementErrorCode.INSTANCE_NOT_FOUND));
        if (instance.getPlatform() != botScopeCreate.platform()) {
            throw new BusinessException(BotManagementErrorCode.SCOPE_PLATFORM_MISMATCH);
        }
        String scopeType = CharSequenceUtil.trim(botScopeCreate.scopeType()).toUpperCase();
        String scopeKey = CharSequenceUtil.trim(botScopeCreate.scopeKey());
        if (scopeRepository.findByPlatformAndScopeTypeAndScopeKeyAndBotInstanceId(botScopeCreate.platform().name(),
            scopeType, scopeKey, instance.getId()).isPresent()) {
            throw new BusinessException(BotManagementErrorCode.SCOPE_CONFLICT);
        }
        BotScope scope = new BotScope();
        scope.setPlatform(botScopeCreate.platform().name());
        scope.setScopeType(scopeType);
        scope.setScopeKey(scopeKey);
        scope.setBotInstanceId(instance.getId());
        scope.setDisplayName(trimToNull(botScopeCreate.displayName()));
        scope.setEnabled(botScopeCreate.enabled());
        BotScope saved = scopeRepository.save(scope);
        if (BooleanUtil.isTrue(botScopeCreate.syncMembers())) {
            synchronizeMembers(saved, botScopeCreate.platform(), scopeType, scopeKey, instance);
        }
        return saved.getId();
    }

    /**
     * 更新机器人作用域管理。
     *
     * @param id 目标机器人作用域管理的标识
     * @param botScopeUpdate 机器人作用域更新
     */
    @Override
    @Transactional
    public void update(long id, BotScopeUpdateDTO botScopeUpdate) {
        BotScope scope = scope(id);
        scope.setDisplayName(trimToNull(botScopeUpdate.displayName()));
        scope.setEnabled(botScopeUpdate.enabled());
        scopeRepository.save(scope);
    }

    /**
     * 删除机器人作用域管理。
     *
     * @param id 目标机器人作用域管理的标识
     */
    @Override
    @Transactional
    public void delete(long id) {
        if (!scopeRepository.existsById(id)) {
            throw new BusinessException(BotManagementErrorCode.GROUP_SCOPE_NOT_FOUND);
        }
        memberRepository.deleteAllByScopeId(id);
        memberRepository.flush();
        scopeRepository.deleteById(id);
    }

    /**
     * 返回符合当前条件的成员集合。
     *
     * @param scopeId 作用域标识
     * @return 匹配到的机器人作用域成员DTO列表
     */
    @Override
    public List<BotScopeMemberDTO> members(long scopeId) {
        scope(scopeId);
        return memberRepository.findAllByScopeIdOrderByMemberRoleAscPlatformUserIdAsc(scopeId).stream()
            .map(member -> new BotScopeMemberDTO(member.getId(), member.getUserId(), member.getPlatformUserId(),
                member.getMemberRole(), member.isEnabled()))
            .toList();
    }

    /**
     * 更新成员。
     *
     * @param scopeId 作用域标识
     * @param memberId 群成员标识
     * @param botScopeMemberUpdate 机器人作用域成员更新
     */
    @Override
    @Transactional
    public void updateMember(long scopeId, long memberId, BotScopeMemberUpdateDTO botScopeMemberUpdate) {
        scope(scopeId);
        BotScopeMember member = memberRepository.findById(memberId).filter(item -> item.getScopeId().equals(scopeId))
            .orElseThrow(() -> new BusinessException(BotManagementErrorCode.GROUP_MEMBER_NOT_FOUND));
        String role = CharSequenceUtil.trim(botScopeMemberUpdate.memberRole()).toUpperCase();
        if (!role.equals("OWNER") && !role.equals("ADMIN") && !role.equals("MEMBER")) {
            throw new BusinessException(BotManagementErrorCode.GROUP_MEMBER_ROLE_INVALID);
        }
        member.setMemberRole(role);
        member.setEnabled(botScopeMemberUpdate.enabled());
        memberRepository.save(member);
    }

    /**
     * 将当前数据转换为条目。
     *
     * @param scope 作用域
     * @return 机器人作用域
     */
    private BotScopeDTO toItem(BotScope scope) {
        BotChannelInstance instance = instanceRepository.findById(scope.getBotInstanceId()).orElse(null);
        return new BotScopeDTO(scope.getId(), BotPlatform.valueOf(scope.getPlatform()), scope.getScopeType(),
            scope.getScopeKey(), scope.getBotInstanceId(), ObjUtil.isNull(instance) ? "-" : instance.getInstanceId(),
            scope.getDisplayName(), scope.isEnabled(), memberRepository.countByScopeId(scope.getId()));
    }

    /**
     * 返回发现。
     *
     * @param instance 实例
     * @param record 记录
     * @return 机器人作用域发现
     */
    private BotScopeDiscoveryDTO discovery(BotChannelInstance instance, BotChannelInstanceRecord record) {
        BotChannelSnapshot botChannelSnapshot =
            channelRegistry.find(new BotChannelKey(instance.getPlatform(), instance.getBotAccountId())).orElse(null);
        BotScopeDiscoveryResult botScopeDiscoveryResult = ObjUtil.isNull(record)
            ? BotScopeDiscoveryResult.unsupported("机器人实例配置不存在") : discoveryRouter.discover(record);
        return new BotScopeDiscoveryDTO(instance.getId(), instance.getInstanceId(), instance.getDisplayName(),
            instance.getPlatform(), ObjUtil.isNull(botChannelSnapshot) ? null : botChannelSnapshot.status(),
            botScopeDiscoveryResult.supported(), botScopeDiscoveryResult.message(),
            botScopeDiscoveryResult.scopes().stream().map(scope -> {
                BotScope existing =
                    scopeRepository.findByPlatformAndScopeTypeAndScopeKeyAndBotInstanceId(instance.getPlatform().name(),
                        scope.scopeType(), scope.scopeKey(), instance.getId()).orElse(null);
                return new BotScopeDiscoveryScopeDTO(scope.scopeType(), scope.scopeKey(), scope.displayName(),
                    scope.memberCount(), ObjUtil.isNotNull(existing),
                    ObjUtil.isNull(existing) ? null : existing.getId(),
                    scope.members().stream().map(member -> new BotScopeDiscoveryMemberDTO(member.platformUserId(),
                        member.displayName(), member.role())).toList(),
                    scope.membersComplete());
            }).toList());
    }

    /**
     * 同步成员集合。
     *
     * @param scope 作用域
     * @param platform 平台
     * @param scopeType 作用域类型
     * @param scopeKey 作用域键
     * @param instance 实例
     */
    private void synchronizeMembers(BotScope scope, BotPlatform platform, String scopeType, String scopeKey,
        BotChannelInstance instance) {
        if (!"GROUP".equals(scopeType)) {
            return;
        }
        BotChannelInstanceRecord record = instanceProvider.findAll().stream()
            .filter(item -> item.instanceId().equals(instance.getInstanceId())).findFirst().orElse(null);
        if (ObjUtil.isNull(record)) {
            return;
        }
        discoveryRouter.discover(record).scopes().stream()
            .filter(item -> item.scopeType().equals(scopeType) && item.scopeKey().equals(scopeKey)).findFirst()
            .ifPresent(item -> item.members().forEach(member -> {
                SysUser user = platform == BotPlatform.ONEBOT
                    ? userRepository.findWithRolesByQqNumber(member.platformUserId()).orElse(null) : null;
                // 未配置后台账号的群成员只保留在发现结果。
                if (user == null) {
                    return;
                }
                BotScopeMember entity =
                    memberRepository.findByScopeIdAndPlatformUserId(scope.getId(), member.platformUserId())
                        .orElseGet(BotScopeMember::new);
                entity.setScopeId(scope.getId());
                entity.setUserId(user.getId());
                entity.setPlatformUserId(member.platformUserId());
                entity.setMemberRole(member.role());
                entity.setEnabled(true);
                memberRepository.save(entity);
            }));
    }

    /**
     * 提供消息或资源的作用域。
     *
     * @param id 目标机器人作用域管理的标识
     * @return 消息或资源的作用域
     */
    private BotScope scope(long id) {
        return scopeRepository.findById(id)
            .orElseThrow(() -> new BusinessException(BotManagementErrorCode.GROUP_SCOPE_NOT_FOUND));
    }

    /**
     * 去除边界空白到空值。
     *
     * @param value 本次操作接收的值
     * @return 将空白值修剪并归一为空值文本
     */
    private String trimToNull(String value) {
        if (CharSequenceUtil.isBlank(value)) {
            return null;
        }
        return CharSequenceUtil.trim(value);
    }
}
