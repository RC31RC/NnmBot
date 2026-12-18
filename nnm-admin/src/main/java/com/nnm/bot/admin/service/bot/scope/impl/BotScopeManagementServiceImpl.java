package com.nnm.bot.admin.service.bot.scope.impl;

import cn.hutool.core.text.CharSequenceUtil;
import cn.hutool.core.util.BooleanUtil;
import cn.hutool.core.util.ObjUtil;
import com.nnm.bot.admin.constant.bot.BotManagementErrorCode;
import com.nnm.bot.admin.pojo.dto.bot.scope.BotScopeAccountDTO;
import com.nnm.bot.admin.pojo.dto.bot.scope.BotScopeCreateDTO;
import com.nnm.bot.admin.pojo.dto.bot.scope.BotScopeDTO;
import com.nnm.bot.admin.pojo.dto.bot.scope.BotScopeDiscoveryDTO;
import com.nnm.bot.admin.pojo.dto.bot.scope.BotScopeDiscoveryMemberDTO;
import com.nnm.bot.admin.pojo.dto.bot.scope.BotScopeDiscoveryScopeDTO;
import com.nnm.bot.admin.pojo.dto.bot.scope.BotScopeMemberCountDTO;
import com.nnm.bot.admin.pojo.dto.bot.scope.BotScopeMemberDTO;
import com.nnm.bot.admin.pojo.dto.bot.scope.BotScopeMemberUpdateDTO;
import com.nnm.bot.admin.pojo.dto.bot.scope.BotScopeUpdateDTO;
import com.nnm.bot.admin.pojo.entity.bot.channel.BotChannelInstance;
import com.nnm.bot.admin.pojo.entity.bot.scope.BotScope;
import com.nnm.bot.admin.pojo.entity.bot.scope.BotScopeMember;
import com.nnm.bot.admin.repository.bot.channel.BotChannelInstanceRepository;
import com.nnm.bot.admin.repository.bot.scope.BotScopeMemberRepository;
import com.nnm.bot.admin.repository.bot.scope.BotScopeRepository;
import com.nnm.bot.admin.repository.system.SysUserRepository;
import com.nnm.bot.admin.service.bot.scope.BotScopeManagementService;
import com.nnm.bot.common.error.BusinessException;
import com.nnm.bot.core.channel.constant.BotPlatform;
import com.nnm.bot.core.channel.model.BotChannelInstanceRecord;
import com.nnm.bot.core.channel.model.BotChannelKey;
import com.nnm.bot.core.channel.model.BotChannelSnapshot;
import com.nnm.bot.core.channel.model.BotDiscoveredMember;
import com.nnm.bot.core.channel.model.BotScopeDiscoveryResult;
import com.nnm.bot.core.channel.port.BotChannelInstanceProvider;
import com.nnm.bot.core.channel.registry.BotChannelRegistry;
import com.nnm.bot.core.channel.runtime.BotScopeDiscoveryRouter;
import jakarta.annotation.Resource;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 管理人工确认的机器人作用域及其平台成员资料。 */
@Service
public class BotScopeManagementServiceImpl implements BotScopeManagementService {

    @Resource
    private BotScopeRepository botScopeRepository;
    @Resource
    private BotScopeMemberRepository botScopeMemberRepository;
    @Resource
    private BotChannelInstanceRepository botChannelInstanceRepository;
    @Resource
    private BotChannelInstanceProvider botChannelInstanceProvider;
    @Resource
    private BotScopeDiscoveryRouter botScopeDiscoveryRouter;
    @Resource
    private BotChannelRegistry botChannelRegistry;
    @Resource
    private SysUserRepository sysUserRepository;

    /**
     * 返回符合当前条件的发现集合。
     *
     * @return 匹配到的机器人作用域发现DTO列表
     */
    @Override
    public List<BotScopeDiscoveryDTO> discover() {
        Map<String, BotChannelInstanceRecord> records = botChannelInstanceProvider.findAll().stream()
            .collect(Collectors.toMap(BotChannelInstanceRecord::instanceId, Function.identity()));
        Map<ScopeIdentity,
            Long> savedScopes = botScopeRepository.findAll().stream()
                .collect(Collectors.toMap(scope -> new ScopeIdentity(scope.getPlatform(), scope.getScopeType(),
                    scope.getScopeKey(), scope.getBotInstanceId()), BotScope::getId));
        return botChannelInstanceRepository.findAllByOrderByPlatformAscInstanceIdAsc().stream()
            .map(instance -> discovery(instance, records.get(instance.getInstanceId()), savedScopes)).toList();
    }

    /** 平台、作用域类型、平台标识与机器人实例共同确定一条绑定。 */
    private record ScopeIdentity(String platform, String scopeType, String scopeKey, Long instanceId) {
    }

    /**
     * 返回符合当前条件的作用域集合。
     *
     * @return 匹配到的机器人作用域DTO列表
     */
    @Override
    public List<BotScopeDTO> scopes() {
        List<BotScope> scopes = botScopeRepository.findAllByOrderByPlatformAscScopeTypeAscScopeKeyAsc();
        if (scopes.isEmpty())
            return List.of();
        Map<Long,
            String> instances = botChannelInstanceRepository
                .findAllById(scopes.stream().map(BotScope::getBotInstanceId).distinct().toList()).stream()
                .collect(Collectors.toMap(BotChannelInstance::getId, BotChannelInstance::getInstanceId));
        Map<Long, Long> counts = botScopeMemberRepository.countMembersByScope().stream()
            .collect(Collectors.toMap(BotScopeMemberCountDTO::scopeId, BotScopeMemberCountDTO::memberCount));
        return scopes.stream()
            .map(scope -> new BotScopeDTO(scope.getId(), BotPlatform.valueOf(scope.getPlatform()), scope.getScopeType(),
                scope.getScopeKey(), scope.getBotInstanceId(), instances.getOrDefault(scope.getBotInstanceId(), "-"),
                scope.getDisplayName(), scope.isEnabled(), counts.getOrDefault(scope.getId(), 0L)))
            .toList();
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
        BotChannelInstance instance = botChannelInstanceRepository.findById(botScopeCreate.botInstanceId())
            .orElseThrow(() -> new BusinessException(BotManagementErrorCode.INSTANCE_NOT_FOUND));
        if (instance.getPlatform() != botScopeCreate.platform()) {
            throw new BusinessException(BotManagementErrorCode.SCOPE_PLATFORM_MISMATCH);
        }
        String scopeType = CharSequenceUtil.trim(botScopeCreate.scopeType()).toUpperCase();
        String scopeKey = CharSequenceUtil.trim(botScopeCreate.scopeKey());
        if (botScopeRepository.findByPlatformAndScopeTypeAndScopeKeyAndBotInstanceId(botScopeCreate.platform().name(),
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
        BotScope saved = botScopeRepository.save(scope);
        if (BooleanUtil.isTrue(botScopeCreate.syncMembers())) {
            initializeKnownGroupMembers(saved, instance);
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
        botScopeRepository.save(scope);
    }

    /**
     * 删除机器人作用域管理。
     *
     * @param id 目标机器人作用域管理的标识
     */
    @Override
    @Transactional
    public void delete(long id) {
        if (!botScopeRepository.existsById(id)) {
            throw new BusinessException(BotManagementErrorCode.GROUP_SCOPE_NOT_FOUND);
        }
        botScopeMemberRepository.deleteAllByScopeId(id);
        botScopeMemberRepository.flush();
        botScopeRepository.deleteById(id);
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
        return botScopeMemberRepository.findAllByScopeIdOrderByMemberRoleAscPlatformUserIdAsc(scopeId).stream()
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
        BotScopeMember member =
            botScopeMemberRepository.findById(memberId).filter(item -> item.getScopeId().equals(scopeId))
                .orElseThrow(() -> new BusinessException(BotManagementErrorCode.GROUP_MEMBER_NOT_FOUND));
        String role = CharSequenceUtil.trim(botScopeMemberUpdate.memberRole()).toUpperCase();
        if (!role.equals("OWNER") && !role.equals("ADMIN") && !role.equals("MEMBER")) {
            throw new BusinessException(BotManagementErrorCode.GROUP_MEMBER_ROLE_INVALID);
        }
        member.setMemberRole(role);
        member.setEnabled(botScopeMemberUpdate.enabled());
        botScopeMemberRepository.save(member);
    }

    /**
     * 返回发现。
     *
     * @param instance 实例
     * @param record 记录
     * @param savedScopes 本轮发现复用的绑定索引
     * @return 机器人作用域发现
     */
    private BotScopeDiscoveryDTO discovery(BotChannelInstance instance, BotChannelInstanceRecord record,
        Map<ScopeIdentity, Long> savedScopes) {
        BotChannelSnapshot botChannelSnapshot =
            botChannelRegistry.find(new BotChannelKey(instance.getPlatform(), instance.getBotAccountId())).orElse(null);
        BotScopeDiscoveryResult botScopeDiscoveryResult = ObjUtil.isNull(record)
            ? BotScopeDiscoveryResult.unsupported("机器人实例配置不存在") : botScopeDiscoveryRouter.discover(record);
        return new BotScopeDiscoveryDTO(instance.getId(), instance.getInstanceId(), instance.getDisplayName(),
            instance.getPlatform(), ObjUtil.isNull(botChannelSnapshot) ? null : botChannelSnapshot.status(),
            botScopeDiscoveryResult.supported(), botScopeDiscoveryResult.message(),
            botScopeDiscoveryResult.scopes().stream().map(scope -> {
                Long scopeId = savedScopes.get(new ScopeIdentity(instance.getPlatform().name(), scope.scopeType(),
                    scope.scopeKey(), instance.getId()));
                return new BotScopeDiscoveryScopeDTO(scope.scopeType(), scope.scopeKey(), scope.displayName(),
                    scope.memberCount(), scopeId != null, scopeId,
                    scope.members().stream().map(member -> new BotScopeDiscoveryMemberDTO(member.platformUserId(),
                        member.displayName(), member.role())).toList(),
                    scope.membersComplete());
            }).toList());
    }

    /** 仅在新建作用域的事务中写入成员，按平台账号去重，同一账号以最后一次发现的角色为准。 */
    private void initializeKnownGroupMembers(BotScope scope, BotChannelInstance instance) {
        if (instance.getPlatform() != BotPlatform.ONEBOT || !"GROUP".equals(scope.getScopeType()))
            return;
        BotChannelInstanceRecord record = botChannelInstanceProvider.findAll().stream()
            .filter(item -> item.instanceId().equals(instance.getInstanceId())).findFirst().orElse(null);
        if (record == null)
            return;
        Map<String, BotDiscoveredMember> members = botScopeDiscoveryRouter.discover(record).scopes().stream()
            .filter(
                item -> item.scopeType().equals(scope.getScopeType()) && item.scopeKey().equals(scope.getScopeKey()))
            .findFirst().stream().flatMap(item -> item.members().stream())
            .collect(Collectors.toMap(BotDiscoveredMember::platformUserId, Function.identity(), (first, last) -> last));
        if (members.isEmpty())
            return;
        List<BotScopeAccountDTO> accounts = sysUserRepository.findScopeAccountsByQqNumberIn(members.keySet());
        botScopeMemberRepository.saveAll(accounts.stream().map(account -> {
            BotScopeMember member = new BotScopeMember();
            member.setScopeId(scope.getId());
            member.setUserId(account.id());
            member.setPlatformUserId(account.qqNumber());
            member.setMemberRole(members.get(account.qqNumber()).role());
            member.setEnabled(true);
            return member;
        }).toList());
    }

    /**
     * 提供消息或资源的作用域。
     *
     * @param id 目标机器人作用域管理的标识
     * @return 消息或资源的作用域
     */
    private BotScope scope(long id) {
        return botScopeRepository.findById(id)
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
