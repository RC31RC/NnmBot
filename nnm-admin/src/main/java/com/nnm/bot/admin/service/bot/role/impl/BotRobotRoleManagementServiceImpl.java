package com.nnm.bot.admin.service.bot.role.impl;

import cn.hutool.core.util.BooleanUtil;
import cn.hutool.core.text.CharSequenceUtil;

import com.nnm.bot.admin.constant.bot.BotManagementErrorCode;
import java.util.ArrayList;
import com.nnm.bot.admin.pojo.entity.bot.channel.BotChannelInstance;

import com.nnm.bot.admin.constant.bot.BotRobotRoleLockPurpose;
import java.util.Comparator;
import cn.hutool.core.util.ObjUtil;

import cn.hutool.core.collection.CollUtil;
import com.nnm.bot.admin.pojo.entity.bot.role.BotRobotRole;
import com.nnm.bot.admin.pojo.entity.bot.role.BotRobotRoleInstance;
import com.nnm.bot.admin.pojo.entity.bot.command.BotCommand;
import com.nnm.bot.admin.pojo.entity.bot.command.BotCommandRobotRole;
import com.nnm.bot.admin.pojo.dto.bot.role.BotRobotRoleDTO;
import com.nnm.bot.admin.pojo.dto.bot.role.BotRobotRoleSaveDTO;
import com.nnm.bot.admin.repository.bot.channel.BotChannelInstanceRepository;
import com.nnm.bot.admin.repository.bot.command.BotCommandRepository;
import com.nnm.bot.admin.repository.bot.command.BotCommandRobotRoleRepository;
import com.nnm.bot.admin.repository.bot.role.BotRobotRoleInstanceRepository;
import com.nnm.bot.admin.repository.bot.role.BotRobotRoleRepository;
import com.nnm.bot.admin.service.bot.role.BotRobotRoleManagementService;
import com.nnm.bot.core.plugin.registry.CommandRegistry;
import com.nnm.bot.core.plugin.registry.CommandRegistryInvalidator;
import com.nnm.bot.core.plugin.api.CommandDescriptor;
import com.nnm.bot.core.plugin.constant.SystemCommandCodes;
import io.github.rdt.lock.LockKey;
import io.github.rdt.lock.RdtLock;
import io.github.rdt.lock.DistributedLockManager;
import com.nnm.bot.common.error.BusinessException;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/** 维护机器人角色、实例分配及角色允许执行的命令。 */
@Service
public class BotRobotRoleManagementServiceImpl implements BotRobotRoleManagementService {

    @Resource
    private BotRobotRoleRepository roleRepository;
    @Resource
    private BotRobotRoleInstanceRepository instanceBindingRepository;
    @Resource
    private BotCommandRobotRoleRepository commandBindingRepository;
    @Resource
    private BotChannelInstanceRepository instanceRepository;
    @Resource
    private BotCommandRepository commandRepository;
    @Resource
    private CommandRegistry commandRegistry;
    @Resource
    private CommandRegistryInvalidator commandInvalidator;
    @Resource
    private DistributedLockManager distributedLockManager;

    /**
     * list机器人能力角色管理。
     *
     * @return 匹配到的机器人能力角色DTO列表
     */
    @Override
    public List<BotRobotRoleDTO> list() {
        List<BotRobotRole> roles =
            roleRepository.findAll().stream().sorted(Comparator.comparing(BotRobotRole::getId)).toList();
        if (roles.isEmpty())
            return List.of();
        List<Long> roleIds = roles.stream().map(BotRobotRole::getId).toList();
        List<BotRobotRoleInstance> instanceBindings = instanceBindingRepository.findAllByRobotRoleIdIn(roleIds);
        List<BotCommandRobotRole> commandBindings = commandBindingRepository.findAllByRobotRoleIdIn(roleIds);
        Map<Long, List<BotRobotRoleInstance>> instancesByRole =
            instanceBindings.stream().collect(Collectors.groupingBy(BotRobotRoleInstance::getRobotRoleId));
        Map<Long, List<BotCommandRobotRole>> commandsByRole =
            commandBindings.stream().collect(Collectors.groupingBy(BotCommandRobotRole::getRobotRoleId));
        Set<Long> instanceIds =
            instanceBindings.stream().map(BotRobotRoleInstance::getBotInstanceId).collect(Collectors.toSet());
        Set<Long> commandIds =
            commandBindings.stream().map(BotCommandRobotRole::getCommandId).collect(Collectors.toSet());
        Map<Long, BotChannelInstance> instances =
            instanceIds.isEmpty() ? Map.of() : instanceRepository.findAllById(instanceIds).stream()
                .collect(Collectors.toMap(BotChannelInstance::getId, Function.identity()));
        Map<Long, BotCommand> commands = commandIds.isEmpty() ? Map.of() : commandRepository.findAllById(commandIds)
            .stream().collect(Collectors.toMap(BotCommand::getId, Function.identity()));
        return roles.stream().map(role -> toItem(role, instancesByRole.getOrDefault(role.getId(), List.of()),
            commandsByRole.getOrDefault(role.getId(), List.of()), instances, commands)).toList();
    }

    /**
     * 创建机器人能力角色管理。
     *
     * @param botRobotRoleSave 机器人能力角色保存
     * @return 创建
     */
    @Override
    @Transactional
    public long create(BotRobotRoleSaveDTO botRobotRoleSave) {
        BotRobotRole role = new BotRobotRole();
        apply(role, botRobotRoleSave);
        role = roleRepository.save(role);
        saveInstanceBindings(role, botRobotRoleSave.botInstanceIds());
        saveCommandBindings(role, botRobotRoleSave.commandCodes());
        commandInvalidator.invalidateAfterCommit();
        return role.getId();
    }

    /**
     * 更新机器人能力角色管理。
     *
     * @param id 目标机器人能力角色管理的标识
     * @param request 业务输入中的机器人能力角色保存
     */
    @Override
    @Transactional
    public void update(long id, BotRobotRoleSaveDTO request) {
        BotRobotRole role = role(id);
        apply(role, request);
        if (ObjUtil.isNotNull(request.botInstanceIds())) {
            saveInstanceBindings(role, request.botInstanceIds());
        }
        saveCommandBindings(role, request.commandCodes());
        commandInvalidator.invalidateAfterCommit();
    }

    /**
     * 分配实例角色集合。
     *
     * @param instanceId 实例标识
     * @param roleIds 角色标识集合
     */
    @Override
    @Transactional
    @RdtLock
    public void assignInstanceRoles(long instanceId, List<Long> roleIds) {
        // 使用 RDT 锁保护同一实例的角色全集，数据库只负责普通查询和唯一约束。
        distributedLockManager.lock(LockKey.forOperation(BotRobotRoleManagementServiceImpl.class,
            BotRobotRoleLockPurpose.INSTANCE_ROLES.key(), instanceId));
        instanceRepository.findById(instanceId)
            .orElseThrow(() -> new BusinessException(BotManagementErrorCode.INSTANCE_NOT_FOUND));
        Set<Long> targetRoleIds = CollUtil.isEmpty(roleIds) ? Set.of()
            : roleIds.stream().filter(ObjUtil::isNotNull).collect(Collectors.toSet());
        if (roleRepository.findAllById(targetRoleIds).size() != targetRoleIds.size()) {
            throw new BusinessException(BotManagementErrorCode.ROBOT_ROLE_UNKNOWN);
        }

        List<BotRobotRoleInstance> currentBindings = instanceBindingRepository.findAllByBotInstanceId(instanceId);
        Set<Long> currentRoleIds =
            currentBindings.stream().map(BotRobotRoleInstance::getRobotRoleId).collect(Collectors.toSet());

        List<BotRobotRoleInstance> obsoleteBindings =
            currentBindings.stream().filter(binding -> !targetRoleIds.contains(binding.getRobotRoleId())).toList();
        if (CollUtil.isNotEmpty(obsoleteBindings)) {
            instanceBindingRepository.deleteAll(obsoleteBindings);
            instanceBindingRepository.flush();
        }

        List<BotRobotRoleInstance> missingBindings =
            targetRoleIds.stream().filter(roleId -> !currentRoleIds.contains(roleId)).map(roleId -> {
                BotRobotRoleInstance binding = new BotRobotRoleInstance();
                binding.setRobotRoleId(roleId);
                binding.setBotInstanceId(instanceId);
                return binding;
            }).toList();
        if (CollUtil.isNotEmpty(missingBindings)) {
            instanceBindingRepository.saveAll(missingBindings);
        }
        if (CollUtil.isNotEmpty(obsoleteBindings) || CollUtil.isNotEmpty(missingBindings))
            commandInvalidator.invalidateAfterCommit();
    }

    /**
     * 删除机器人能力角色管理。
     *
     * @param id 目标机器人能力角色管理的标识
     */
    @Override
    @Transactional
    public void delete(long id) {
        BotRobotRole role = role(id);
        if (instanceBindingRepository.existsByRobotRoleId(id)) {
            throw new BusinessException(BotManagementErrorCode.ROBOT_ROLE_IN_USE);
        }
        // 命令关联是角色的能力定义，删除角色时一并清理，避免留下悬挂关联。
        commandBindingRepository.deleteAllByRobotRoleId(id);
        commandBindingRepository.flush();
        roleRepository.delete(role);
        commandInvalidator.invalidateAfterCommit();
    }

    /**
     * 保存实例绑定集合。
     *
     * @param role 角色
     * @param botInstanceIds 机器人实例标识集合
     */
    private void saveInstanceBindings(BotRobotRole role, List<Long> botInstanceIds) {
        List<Long> ids = CollUtil.isEmpty(botInstanceIds) ? List.of() : botInstanceIds;
        Set<Long> targetInstanceIds = new HashSet<>(ids);
        if (targetInstanceIds.size() != ids.size()
            || instanceRepository.findAllById(targetInstanceIds).size() != targetInstanceIds.size()) {
            throw new BusinessException(BotManagementErrorCode.ROBOT_ROLE_INSTANCE_INVALID);
        }

        List<BotRobotRoleInstance> currentBindings = instanceBindingRepository.findAllByRobotRoleId(role.getId());
        Set<Long> currentInstanceIds =
            currentBindings.stream().map(BotRobotRoleInstance::getBotInstanceId).collect(Collectors.toSet());
        List<BotRobotRoleInstance> obsoleteBindings = currentBindings.stream()
            .filter(binding -> !targetInstanceIds.contains(binding.getBotInstanceId())).toList();
        if (CollUtil.isNotEmpty(obsoleteBindings)) {
            instanceBindingRepository.deleteAll(obsoleteBindings);
            instanceBindingRepository.flush();
        }

        List<BotRobotRoleInstance> missingBindings = targetInstanceIds.stream()
            .filter(instanceId -> !currentInstanceIds.contains(instanceId)).map(instanceId -> {
                BotRobotRoleInstance binding = new BotRobotRoleInstance();
                binding.setRobotRoleId(role.getId());
                binding.setBotInstanceId(instanceId);
                return binding;
            }).toList();
        if (CollUtil.isNotEmpty(missingBindings)) {
            instanceBindingRepository.saveAll(missingBindings);
        }
    }

    /**
     * 将当前数据转换为条目。
     *
     * @param role 角色
     * @param instanceBindings 实例绑定集合
     * @param commandBindings 命令绑定集合
     * @param instances 实例集合
     * @param commands 命令
     * @return 机器人能力角色
     */
    private BotRobotRoleDTO toItem(BotRobotRole role, List<BotRobotRoleInstance> instanceBindings,
        List<BotCommandRobotRole> commandBindings, Map<Long, BotChannelInstance> instances,
        Map<Long, BotCommand> commands) {
        return new BotRobotRoleDTO(role.getId(), role.getName(), role.getDescription(), role.isEnabled(),
            instanceBindings.stream().map(binding -> instances.get(binding.getBotInstanceId()))
                .filter(ObjUtil::isNotNull).sorted(Comparator.comparing(BotChannelInstance::getId))
                .map(instance -> new BotRobotRoleDTO.ListItemBindingDTO(instance.getId(), instance.getInstanceId(),
                    instance.getDisplayName()))
                .toList(),
            commandBindings.stream().map(binding -> commands.get(binding.getCommandId())).filter(ObjUtil::isNotNull)
                .sorted(Comparator.comparing(BotCommand::getGameCode).thenComparing(BotCommand::getCode))
                .map(command -> new BotRobotRoleDTO.CommandBindingDTO(command.getCode(), command.getName(),
                    command.getGameCode()))
                .toList(),
            role.getCreatedAt(), role.getUpdatedAt());
    }

    /**
     * 返回角色。
     *
     * @param id 目标机器人能力角色管理的标识
     * @return 机器人能力角色
     */
    private BotRobotRole role(long id) {
        return roleRepository.findById(id)
            .orElseThrow(() -> new BusinessException(BotManagementErrorCode.ROBOT_ROLE_NOT_FOUND));
    }

    /**
     * 应用机器人能力角色管理。
     *
     * @param role 角色
     * @param request 业务输入中的机器人能力角色保存
     */
    private void apply(BotRobotRole role, BotRobotRoleSaveDTO request) {
        role.setName(CharSequenceUtil.trim(request.name()));
        role.setDescription(trimToNull(request.description()));
        role.setEnabled(BooleanUtil.isTrue(request.enabled()));
    }

    /**
     * 保存命令绑定集合。
     *
     * @param role 角色
     * @param commandCodes 命令编码集合
     */
    private void saveCommandBindings(BotRobotRole role, List<String> commandCodes) {
        Set<String> codeSet = new HashSet<>(SystemCommandCodes.CAPABILITY_EXEMPT);
        if (!CollUtil.isEmpty(commandCodes)) {
            commandCodes.stream().filter(CharSequenceUtil::isNotBlank)
                .map(code -> CharSequenceUtil.trim(code).toLowerCase(Locale.ROOT)).forEach(codeSet::add);
        }
        List<String> codes = codeSet.stream().sorted().toList();
        Map<String,
            BotCommand> commands = commandRegistry.descriptors().stream()
                .filter(descriptor -> codes.contains(descriptor.code().toLowerCase(Locale.ROOT)))
                .collect(Collectors.toMap(
                    descriptor -> descriptor.code().toLowerCase(Locale.ROOT), descriptor -> commandRepository
                        .findByCodeIgnoreCase(descriptor.code()).orElseGet(() -> createDefaultCommand(descriptor)),
                    (left, right) -> left));
        if (commands.size() != codes.size()) {
            throw new BusinessException(BotManagementErrorCode.ROBOT_ROLE_COMMAND_UNKNOWN);
        }
        Set<Long> targetIds = commands.values().stream().map(BotCommand::getId).collect(Collectors.toSet());
        List<BotCommandRobotRole> current = commandBindingRepository.findAllByRobotRoleId(role.getId());
        Set<Long> currentIds = current.stream().map(BotCommandRobotRole::getCommandId).collect(Collectors.toSet());
        List<BotCommandRobotRole> removed =
            current.stream().filter(binding -> !targetIds.contains(binding.getCommandId())).toList();
        if (!removed.isEmpty())
            commandBindingRepository.deleteAll(removed);
        List<BotCommandRobotRole> added = new ArrayList<>();
        for (String code : codes) {
            if (currentIds.contains(commands.get(code).getId()))
                continue;
            BotCommandRobotRole binding = new BotCommandRobotRole();
            binding.setCommandId(commands.get(code).getId());
            binding.setRobotRoleId(role.getId());
            added.add(binding);
        }
        if (!added.isEmpty())
            commandBindingRepository.saveAll(added);
    }

    /**
     * 创建默认命令。
     *
     * @param descriptor 描述符
     * @return 机器人命令
     */
    private BotCommand createDefaultCommand(CommandDescriptor descriptor) {
        BotCommand botCommand = new BotCommand();
        botCommand.setCode(descriptor.code());
        botCommand.setName(descriptor.name());
        botCommand.setGameCode("system");
        botCommand.setDescription(descriptor.description());
        botCommand.setEnabled(true);
        botCommand.setCooldownSeconds(0);
        return commandRepository.save(botCommand);
    }

    /**
     * 去除边界空白到空值。
     *
     * @param value 本次操作接收的值
     * @return 将空白值修剪并归一为空值文本
     */
    private String trimToNull(String value) {
        return CharSequenceUtil.isBlank(value) ? null : CharSequenceUtil.trim(value);
    }
}
