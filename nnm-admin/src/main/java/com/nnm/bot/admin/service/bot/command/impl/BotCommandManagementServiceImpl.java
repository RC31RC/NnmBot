package com.nnm.bot.admin.service.bot.command.impl;

import cn.hutool.core.text.CharSequenceUtil;

import com.nnm.bot.admin.constant.bot.BotManagementErrorCode;
import java.util.stream.Collectors;
import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.util.BooleanUtil;

import cn.hutool.core.collection.CollUtil;
import com.nnm.bot.admin.pojo.entity.bot.command.BotCommand;
import com.nnm.bot.admin.pojo.entity.bot.command.BotCommandAlias;
import com.nnm.bot.admin.pojo.entity.bot.command.BotCommandCost;
import com.nnm.bot.admin.pojo.entity.bot.command.BotCommandRobotRole;
import com.nnm.bot.admin.pojo.entity.bot.role.BotRobotRole;
import com.nnm.bot.admin.pojo.entity.bot.command.BotCommandRole;
import com.nnm.bot.admin.pojo.entity.system.SysRole;
import com.nnm.bot.admin.pojo.dto.bot.command.BotCommandCostDTO;
import com.nnm.bot.admin.pojo.dto.bot.command.BotCommandCostSaveDTO;
import com.nnm.bot.admin.pojo.dto.bot.command.BotCommandDTO;
import com.nnm.bot.admin.pojo.dto.bot.command.BotCommandDTO.SystemRoleDTO;
import com.nnm.bot.admin.pojo.dto.bot.command.BotCommandRoleDTO;
import com.nnm.bot.admin.pojo.dto.bot.command.BotCommandRoleSaveDTO;
import com.nnm.bot.admin.pojo.dto.bot.command.BotCommandSaveDTO;
import com.nnm.bot.admin.pojo.dto.bot.command.BotCommandSystemRoleSaveDTO;
import com.nnm.bot.admin.pojo.dto.bot.command.BotCommandTriggerDTO;
import com.nnm.bot.admin.pojo.dto.bot.command.BotCommandTriggerSaveDTO;
import com.nnm.bot.admin.repository.bot.command.BotCommandAliasRepository;
import com.nnm.bot.admin.repository.bot.command.BotCommandCostRepository;
import com.nnm.bot.admin.repository.bot.command.BotCommandRepository;
import com.nnm.bot.admin.repository.bot.command.BotCommandRobotRoleRepository;
import com.nnm.bot.admin.repository.bot.command.BotCommandRoleRepository;
import com.nnm.bot.admin.repository.system.SysRoleRepository;
import com.nnm.bot.admin.service.bot.command.BotCommandManagementService;
import com.nnm.bot.core.plugin.constant.CommandBoundaryPolicy;
import com.nnm.bot.core.plugin.api.CommandDescriptor;
import com.nnm.bot.core.plugin.api.BotPlugin;
import com.nnm.bot.core.plugin.api.CommandMetadataDTO;
import com.nnm.bot.core.plugin.registry.CommandRegistry;
import com.nnm.bot.core.plugin.registry.CommandRegistryInvalidator;
import com.nnm.bot.core.plugin.registry.RuntimeCommand;
import com.nnm.bot.admin.repository.bot.role.BotRobotRoleRepository;
import com.nnm.bot.common.validation.BusinessAssert;
import com.nnm.bot.common.error.BusinessException;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collections;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.LinkedHashSet;
import java.util.Comparator;
import java.util.ArrayList;

/** 读取命令定义并维护管理端命令配置、授权与成本。 */
@Service
public class BotCommandManagementServiceImpl implements BotCommandManagementService {

    @Resource
    private CommandRegistry commandRegistry;
    @Resource
    private CommandRegistryInvalidator commandInvalidator;
    @Resource
    private BotCommandRepository commandRepository;
    @Resource
    private BotCommandAliasRepository aliasRepository;
    @Resource
    private BotCommandRobotRoleRepository commandRoleRepository;
    @Resource
    private BotCommandCostRepository costRepository;
    @Resource
    private BotRobotRoleRepository roleRepository;
    @Resource
    private BotCommandRoleRepository systemRoleBindingRepository;
    @Resource
    private SysRoleRepository systemRoleRepository;

    /**
     * 提供可供展示或选择的命令。
     *
     * @return 可供展示或选择的命令
     */
    @Override
    public List<BotCommandDTO> commands() {
        Map<String, BotCommand> configured =
            commandRepository.findAll().stream().collect(Collectors.toMap(command -> normalize(command.getCode()),
                command -> command, (left, right) -> right, LinkedHashMap::new));
        Map<String,
            BotPlugin<?>> plugins = commandRegistry.allPlugins().stream()
                .collect(Collectors.toMap(plugin -> normalize(commandRegistry.metadata(plugin).code()),
                    plugin -> plugin, (left, right) -> left, LinkedHashMap::new));
        Set<String> codes = new LinkedHashSet<>(plugins.keySet());
        codes.addAll(configured.keySet());
        Map<Long, List<SystemRoleDTO>> systemRolesByCommand = loadSystemRolesByCommand();
        return codes.stream().map(code -> toItem(plugins.get(code), configured.get(code), systemRolesByCommand))
            .sorted(Comparator.comparing(BotCommandDTO::gameCode).thenComparing(BotCommandDTO::code,
                String.CASE_INSENSITIVE_ORDER))
            .toList();
    }

    /**
     * 更新机器人命令管理。
     *
     * @param code 目标机器人命令管理的编码
     * @param request 业务输入中的机器人命令保存
     */
    @Override
    @Transactional
    public void update(String code, BotCommandSaveDTO request) {
        BotPlugin<?> plugin = commandRegistry.plugin(code)
            .orElseThrow(() -> new BusinessException(BotManagementErrorCode.COMMAND_NOT_FOUND));
        CommandDescriptor descriptor = commandRegistry.command(code).map(RuntimeCommand::descriptor).orElseGet(() -> {
            CommandMetadataDTO metadata = commandRegistry.metadata(plugin);
            return new CommandDescriptor(metadata.code(), metadata.name(), List.of(), "", "", metadata.matchType(),
                metadata.order());
        });
        BotCommand botCommand = commandRepository.findByCodeIgnoreCase(code).orElseGet(BotCommand::new);
        botCommand.setCode(descriptor.code());
        botCommand.setName(valueOr(request.name(), descriptor.name()));
        botCommand.setGameCode(resolveGameCode(botCommand, descriptor.code(), request.gameCode()));
        botCommand.setDescription(valueOr(request.description(), descriptor.description()));
        botCommand.setEnabled(BooleanUtil.isTrue(request.enabled()));
        botCommand
            .setCooldownSeconds(Math.max(0, ObjUtil.isNull(request.cooldownSeconds()) ? 0 : request.cooldownSeconds()));
        botCommand.setMentionInvoker(BooleanUtil.isTrue(request.mentionInvoker()));
        botCommand.setPermissionOverride(request.permissionOverride());
        botCommand.setGroupRoleRequired(normalizeGroupRole(request.groupRoleRequired()));
        botCommand.setMemberRecordRequired(request.memberRecordRequired());
        BotCommand saved = commandRepository.save(botCommand);

        Map<String, BotCommandTriggerSaveDTO> triggers = normalizeTriggers(request.triggers());
        synchronizeTriggers(saved.getId(), triggers);
        commandInvalidator.invalidateAfterCommit();
    }

    /**
     * 提供匹配到的角色。
     *
     * @param code 目标机器人命令管理的编码
     * @return 匹配到的角色
     */
    @Override
    public List<BotCommandRoleDTO> roles(String code) {
        BotCommand command = commandRepository.findByCodeIgnoreCase(code)
            .orElseThrow(() -> new BusinessException(BotManagementErrorCode.COMMAND_NOT_FOUND));
        Map<Long, BotCommandRobotRole> assigned = commandRoleRepository.findAllByCommandId(command.getId()).stream()
            .collect(Collectors.toMap(BotCommandRobotRole::getRobotRoleId, item -> item));
        return roleRepository.findAll().stream().sorted(Comparator.comparing(BotRobotRole::getId))
            .map(role -> new BotCommandRoleDTO(role.getId(), role.getName(), role.isEnabled(),
                assigned.containsKey(role.getId())))
            .toList();
    }

    /**
     * 更新角色集合。
     *
     * @param code 目标机器人命令管理的编码
     * @param request 业务输入中的机器人命令角色保存
     */
    @Override
    @Transactional
    public void updateRoles(String code, BotCommandRoleSaveDTO request) {
        BotCommand command = commandRepository.findByCodeIgnoreCase(code)
            .orElseThrow(() -> new BusinessException(BotManagementErrorCode.COMMAND_NOT_FOUND));
        Map<Long, BotRobotRole> roles = roleRepository.findAllById(request.roleIds()).stream()
            .collect(Collectors.toMap(BotRobotRole::getId, item -> item));
        if (roles.size() != request.roleIds().size()) {
            throw new BusinessException(BotManagementErrorCode.COMMAND_ROLE_UNKNOWN);
        }
        List<BotCommandRobotRole> current = commandRoleRepository.findAllByCommandId(command.getId());
        Set<Long> currentIds = current.stream().map(BotCommandRobotRole::getRobotRoleId).collect(Collectors.toSet());
        List<BotCommandRobotRole> removed =
            current.stream().filter(binding -> !roles.containsKey(binding.getRobotRoleId())).toList();
        if (!removed.isEmpty())
            commandRoleRepository.deleteAll(removed);
        List<BotCommandRobotRole> added = new ArrayList<>();
        for (Long roleId : request.roleIds()) {
            if (currentIds.contains(roleId))
                continue;
            BotCommandRobotRole binding = new BotCommandRobotRole();
            binding.setCommandId(command.getId());
            binding.setRobotRoleId(roleId);
            added.add(binding);
        }
        if (!added.isEmpty())
            commandRoleRepository.saveAll(added);
        if (CollUtil.isNotEmpty(removed) || CollUtil.isNotEmpty(added))
            commandInvalidator.invalidateAfterCommit();
    }

    /**
     * 提取关联命令权限的系统角色标识。
     *
     * @param code 目标机器人命令管理的编码
     * @return 匹配到的长整数列表
     */
    @Override
    public List<Long> systemRoleIds(String code) {
        BotCommand command = commandRepository.findByCodeIgnoreCase(code)
            .orElseThrow(() -> new BusinessException(BotManagementErrorCode.COMMAND_NOT_FOUND));
        return systemRoleBindingRepository.findAllByCommandId(command.getId()).stream().map(BotCommandRole::getRoleId)
            .distinct().toList();
    }

    /**
     * 更新系统角色。
     *
     * @param code 目标机器人命令管理的编码
     * @param request 业务输入中的机器人命令系统角色保存
     */
    @Override
    @Transactional
    public void updateSystemRoles(String code, BotCommandSystemRoleSaveDTO request) {
        BotCommand command = commandRepository.findByCodeIgnoreCase(code)
            .orElseThrow(() -> new BusinessException(BotManagementErrorCode.COMMAND_NOT_FOUND));
        List<Long> roleIds =
            CollUtil.isEmpty(request.roleIds()) ? List.of() : request.roleIds().stream().distinct().toList();
        Map<Long, SysRole> roles =
            systemRoleRepository.findAllById(roleIds).stream().collect(Collectors.toMap(SysRole::getId, item -> item));
        if (roles.size() != roleIds.size()) {
            throw new BusinessException(BotManagementErrorCode.COMMAND_SYSTEM_ROLE_UNKNOWN);
        }
        List<BotCommandRole> current = systemRoleBindingRepository.findAllByCommandId(command.getId());
        Set<Long> currentIds = current.stream().map(BotCommandRole::getRoleId).collect(Collectors.toSet());
        List<BotCommandRole> removed =
            current.stream().filter(binding -> !roles.containsKey(binding.getRoleId())).toList();
        if (!removed.isEmpty())
            systemRoleBindingRepository.deleteAll(removed);
        List<BotCommandRole> added = new ArrayList<>();
        for (Long roleId : roleIds) {
            if (currentIds.contains(roleId))
                continue;
            BotCommandRole binding = new BotCommandRole();
            binding.setCommandId(command.getId());
            binding.setRoleId(roleId);
            added.add(binding);
        }
        if (!added.isEmpty()) {
            systemRoleBindingRepository.saveAll(added);
            if (current.isEmpty()) {
                command.setMemberRecordRequired(true);
            }
        }
        if (CollUtil.isNotEmpty(removed) || CollUtil.isNotEmpty(added))
            commandInvalidator.invalidateAfterCommit();
    }

    /**
     * 同步触发词集合。
     *
     * @param commandId 命令标识
     * @param target 目标
     */
    private void synchronizeTriggers(long commandId, Map<String, BotCommandTriggerSaveDTO> target) {
        List<BotCommandAlias> current = aliasRepository.findAllByCommandId(commandId);
        Map<String, BotCommandAlias> retained = new LinkedHashMap<>();
        List<BotCommandAlias> removed = new ArrayList<>();
        for (BotCommandAlias alias : current) {
            String key = normalize(alias.getAliasName());
            if (!target.containsKey(key) || retained.putIfAbsent(key, alias) != null)
                removed.add(alias);
        }
        if (!removed.isEmpty()) {
            aliasRepository.deleteAll(removed);
            aliasRepository.flush();
        }
        List<BotCommandAlias> writing = new ArrayList<>();
        target.forEach((key, trigger) -> {
            BotCommandAlias alias = retained.get(key);
            if (alias == null) {
                alias = new BotCommandAlias();
                alias.setCommandId(commandId);
            } else if (alias.getAliasName().equals(trigger.name())
                && alias.getBoundaryPolicy() == trigger.boundaryPolicy()) {
                return;
            }
            alias.setAliasName(trigger.name());
            alias.setBoundaryPolicy(trigger.boundaryPolicy());
            writing.add(alias);
        });
        if (!writing.isEmpty())
            aliasRepository.saveAllAndFlush(writing);
    }

    /**
     * 返回消耗积分。
     *
     * @param code 目标机器人命令管理的编码
     * @return 机器人命令消耗积分
     */
    @Override
    public BotCommandCostDTO cost(String code) {
        BotCommand command = commandRepository.findByCodeIgnoreCase(code)
            .orElseThrow(() -> new BusinessException(BotManagementErrorCode.COMMAND_NOT_FOUND));
        BotCommandCost cost = costRepository.findByCommandId(command.getId()).orElse(null);
        return new BotCommandCostDTO(command.getCode(), ObjUtil.isNull(cost) ? 0 : cost.getCostPoints(),
            ObjUtil.isNotNull(cost) && cost.isEnabled(), ObjUtil.isNull(cost) ? 0 : cost.getRewardPoints(),
            ObjUtil.isNotNull(cost) && cost.isRewardEnabled());
    }

    /**
     * 更新消耗积分。
     *
     * @param code 目标机器人命令管理的编码
     * @param request 业务输入中的机器人命令消耗积分保存
     */
    @Override
    @Transactional
    public void updateCost(String code, BotCommandCostSaveDTO request) {
        BotCommand command = commandRepository.findByCodeIgnoreCase(code)
            .orElseThrow(() -> new BusinessException(BotManagementErrorCode.COMMAND_NOT_FOUND));
        BotCommandCost existing = costRepository.findByCommandId(command.getId()).orElse(null);
        boolean enabled = BooleanUtil.isTrue(request.enabled());
        if (enabled && (existing == null || !existing.isEnabled())) {
            command.setMemberRecordRequired(true);
        }
        BotCommandCost cost = existing == null ? new BotCommandCost() : existing;
        cost.setCommandId(command.getId());
        cost.setCostPoints(request.costPoints());
        cost.setEnabled(enabled);
        cost.setRewardPoints(request.rewardPoints());
        cost.setRewardEnabled(BooleanUtil.isTrue(request.rewardEnabled()));
        costRepository.save(cost);
        commandInvalidator.invalidateAfterCommit();
    }

    /**
     * 规范化触发词集合。
     *
     * @param triggers 触发词集合
     * @return 按键组织的机器人命令{@code Trigger}保存DTO映射
     */
    private Map<String, BotCommandTriggerSaveDTO> normalizeTriggers(Collection<BotCommandTriggerSaveDTO> triggers) {
        if (CollUtil.isEmpty(triggers)) {
            return Map.of();
        }
        Map<String, BotCommandTriggerSaveDTO> normalized = new LinkedHashMap<>();
        for (BotCommandTriggerSaveDTO trigger : triggers) {
            if (ObjUtil.isNull(trigger) || CharSequenceUtil.isBlank(trigger.name())) {
                continue;
            }
            String value = CharSequenceUtil.trim(trigger.name());
            CommandBoundaryPolicy commandBoundaryPolicy =
                ObjUtil.defaultIfNull(trigger.boundaryPolicy(), CommandBoundaryPolicy.defaultFor(value));
            normalized.putIfAbsent(value.toLowerCase(Locale.ROOT),
                new BotCommandTriggerSaveDTO(value, commandBoundaryPolicy));
        }
        return Collections.unmodifiableMap(normalized);
    }

    /**
     * 加载系统角色按命令。
     *
     * @return 按键组织的列表映射
     */
    private Map<Long, List<SystemRoleDTO>> loadSystemRolesByCommand() {
        List<BotCommandRole> bindings = systemRoleBindingRepository.findAll();
        Set<Long> roleIds = bindings.stream().map(BotCommandRole::getRoleId).collect(Collectors.toSet());
        Map<Long, SysRole> roles =
            systemRoleRepository.findAllById(roleIds).stream().collect(Collectors.toMap(SysRole::getId, role -> role));
        return bindings.stream().sorted(Comparator.comparing(BotCommandRole::getRoleId))
            .collect(Collectors.groupingBy(BotCommandRole::getCommandId, Collectors.mapping(binding -> {
                Long roleId = binding.getRoleId();
                SysRole role = roles.get(roleId);
                return role == null ? new SystemRoleDTO(roleId, null, false)
                    : new SystemRoleDTO(roleId, role.getName(), role.isEnabled());
            }, Collectors.toList())));
    }

    /**
     * 将当前数据转换为条目。
     *
     * @param plugin 插件
     * @param command 命令
     * @param systemRolesByCommand 系统角色按命令
     * @return 机器人命令
     */
    private BotCommandDTO toItem(BotPlugin<?> plugin, BotCommand command,
        Map<Long, List<SystemRoleDTO>> systemRolesByCommand) {
        CommandMetadataDTO metadata = ObjUtil.isNull(plugin) ? null : commandRegistry.metadata(plugin);
        String code = ObjUtil.isNull(command) ? metadata.code() : command.getCode();
        String gameCode = gameCode(command, plugin, code);
        List<BotCommandTriggerDTO> triggers = ObjUtil.isNull(command) ? List.of()
            : aliasRepository.findAllByCommandId(command.getId()).stream()
                .sorted(Comparator.comparing(BotCommandAlias::getId))
                .map(alias -> new BotCommandTriggerDTO(alias.getAliasName(), alias.getBoundaryPolicy())).toList();
        return new BotCommandDTO(ObjUtil.isNull(command) ? null : command.getId(), ObjUtil.isNull(command), code,
            ObjUtil.isNull(command) ? metadata.name() : command.getName(), gameCode,
            ObjUtil.isNull(command) ? "" : command.getDescription(), metadata == null ? null : metadata.matchType(),
            ObjUtil.isNotNull(command) && command.isEnabled(), triggers,
            ObjUtil.isNull(command) ? 0 : command.getCooldownSeconds(),
            ObjUtil.isNotNull(command) && command.isMentionInvoker(),
            ObjUtil.isNull(command) || ObjUtil.isNull(command.getPermissionOverride()) ? ""
                : command.getPermissionOverride(),
            command == null ? List.of() : systemRolesByCommand.getOrDefault(command.getId(), List.of()),
            ObjUtil.isNull(command) ? null : command.getGroupRoleRequired(),
            command != null && command.isMemberRecordRequired(),
            plugin == null ? List.of()
                : commandRegistry.templateScenes(code).stream()
                    .map(scene -> new BotCommandDTO.TemplateSceneDTO(scene.code(), scene.label())).toList(),
            ObjUtil.isNull(command) ? null : command.getCreatedAt(),
            ObjUtil.isNull(command) ? null : command.getUpdatedAt());
    }

    /**
     * 返回规范化。
     *
     * @param code 目标机器人命令管理的编码
     * @return 规范化文本
     */
    private String normalize(String code) {
        return ObjUtil.isNull(code) ? "" : CharSequenceUtil.trim(code).toLowerCase(Locale.ROOT);
    }

    /**
     * 解析游戏编码。
     *
     * @param command 命令
     * @param descriptorCode 描述符编码
     * @param requestedGameCode 请求的游戏编码
     * @return 对应的{@code resolve}游戏编码
     */
    private String resolveGameCode(BotCommand command, String descriptorCode, String requestedGameCode) {
        String pluginGameCode = pluginGameCode(descriptorCode);
        if (ObjUtil.isNotNull(pluginGameCode)) {
            return pluginGameCode;
        }
        if (CharSequenceUtil.isNotBlank(requestedGameCode)) {
            return CharSequenceUtil.trim(requestedGameCode);
        }
        if (ObjUtil.isNotNull(command.getId()) && CharSequenceUtil.isNotBlank(command.getGameCode())) {
            return command.getGameCode();
        }
        return defaultGameCode(descriptorCode);
    }

    /**
     * 规范化群内角色。
     *
     * @param role 角色
     * @return 规范化群内角色文本
     */
    private String normalizeGroupRole(String role) {
        if (CharSequenceUtil.isBlank(role)) {
            return null;
        }
        String normalized = CharSequenceUtil.trim(role).toUpperCase(Locale.ROOT);
        if (!Set.of("OWNER", "ADMIN", "MEMBER").contains(normalized)) {
            throw new BusinessException(BotManagementErrorCode.GROUP_ROLE_INVALID);
        }
        return normalized;
    }

    /**
     * 返回游戏编码。
     *
     * @param command 命令
     * @param plugin 插件
     * @param descriptorCode 描述符编码
     * @return 对应的游戏编码
     */
    private String gameCode(BotCommand command, BotPlugin<?> plugin, String descriptorCode) {
        if (ObjUtil.isNotNull(plugin)) {
            return commandRegistry.metadata(plugin).gameCode();
        }
        if (ObjUtil.isNotNull(command) && CharSequenceUtil.isNotBlank(command.getGameCode())) {
            return command.getGameCode();
        }
        return defaultGameCode(descriptorCode);
    }

    /**
     * 内置插件的业务域由代码归属决定，避免历史数据库中的错误分类导致管理端漏显示。 没有插件实现的纯数据库命令仍然允许由 game_code 管理。
     */
    private String pluginGameCode(String code) {
        return commandRegistry.plugin(code).map(plugin -> commandRegistry.metadata(plugin).gameCode()).orElse(null);
    }

    /**
     * 返回默认游戏编码。
     *
     * @param code 目标机器人命令管理的编码
     * @return 对应的默认游戏编码
     */
    private String defaultGameCode(String code) {
        return Set.of("status", "help", "sign-in", "bind").contains(normalize(code)) ? "system" : "warframe";
    }

    /**
     * 返回值或。
     *
     * @param value 本次操作接收的值
     * @param fallback 降级结果
     * @return 值或文本
     */
    private static String valueOr(String value, String fallback) {
        return CharSequenceUtil.isBlank(value) ? fallback : CharSequenceUtil.trim(value);
    }
}
