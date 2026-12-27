package com.nnm.bot.admin.service.bot.command.impl;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.StrUtil;
import com.nnm.bot.admin.pojo.dto.bot.command.BotCommandInstanceGrantDTO;
import com.nnm.bot.admin.pojo.entity.bot.command.BotCommand;
import com.nnm.bot.admin.pojo.entity.bot.command.BotCommandAlias;
import com.nnm.bot.admin.pojo.entity.bot.command.BotCommandCost;
import com.nnm.bot.admin.pojo.entity.bot.command.BotCommandRobotRole;
import com.nnm.bot.admin.pojo.entity.bot.command.BotCommandRole;
import com.nnm.bot.admin.repository.bot.command.BotCommandAliasRepository;
import com.nnm.bot.admin.repository.bot.command.BotCommandCostRepository;
import com.nnm.bot.admin.repository.bot.command.BotCommandRepository;
import com.nnm.bot.admin.repository.bot.command.BotCommandRobotRoleRepository;
import com.nnm.bot.admin.repository.bot.command.BotCommandRoleRepository;
import com.nnm.bot.core.plugin.api.CommandConfigurationProvider;
import com.nnm.bot.core.plugin.api.CommandCostConfigurationDTO;
import com.nnm.bot.core.plugin.api.CommandDefinitionDTO;
import com.nnm.bot.core.plugin.api.CommandExecutionConfigurationDTO;
import com.nnm.bot.core.plugin.api.CommandPolicyDTO;
import com.nnm.bot.core.plugin.api.CommandTrigger;
import jakarta.annotation.Resource;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * 批量加载数据库命令定义，避免消息执行链产生逐命令和逐消息查询。
 */
@Service
public class DatabaseCommandConfigurationProvider implements CommandConfigurationProvider {

    @Resource
    private BotCommandRepository botCommandRepository;
    @Resource
    private BotCommandAliasRepository botCommandAliasRepository;
    @Resource
    private BotCommandRobotRoleRepository botCommandRobotRoleRepository;
    @Resource
    private BotCommandRoleRepository botCommandRoleRepository;
    @Resource
    private BotCommandCostRepository botCommandCostRepository;

    /**
     * 加载当前范围内的所有命令定义。
     *
     * @return 按键组织的命令定义DTO映射
     */
    @Override
    @Transactional(readOnly = true, propagation = Propagation.REQUIRES_NEW, isolation = Isolation.REPEATABLE_READ)
    public Map<String, CommandDefinitionDTO> loadAll() {
        List<BotCommand> commands = botCommandRepository.findAll();
        if (CollUtil.isEmpty(commands)) {
            return Map.of();
        }

        Map<Long, List<CommandTrigger>> triggersByCommand = triggersByCommand();
        Map<Long, CommandPolicyDTO> policies = policiesByCommand(commands);
        Map<String, CommandDefinitionDTO> definitions = new LinkedHashMap<>();

        for (BotCommand botCommand : commands) {
            CommandExecutionConfigurationDTO configuration =
                new CommandExecutionConfigurationDTO(botCommand.isEnabled(), triggersByCommand.get(botCommand.getId()),
                    botCommand.getPermissionOverride(), botCommand.getCooldownSeconds(), botCommand.isMentionInvoker(),
                    botCommand.isLeadingArgumentsEnabled(), policies.get(botCommand.getId()));
            CommandDefinitionDTO definition = new CommandDefinitionDTO(botCommand.getCode(), botCommand.getName(),
                botCommand.getGameCode(), botCommand.getDescription(), botCommand.getPreferredTrigger(), configuration);
            definitions.put(StrUtil.trim(botCommand.getCode()).toLowerCase(Locale.ROOT), definition);
        }
        return Map.copyOf(definitions);
    }

    /**
     * 按命令标识批量加载执行策略。
     *
     * @param commands 命令
     * @return 按键组织的命令策略DTO映射
     */
    private Map<Long, CommandPolicyDTO> policiesByCommand(List<BotCommand> commands) {
        Set<Long> configured = botCommandRobotRoleRepository.findAll().stream().map(BotCommandRobotRole::getCommandId)
            .collect(Collectors.toSet());
        Map<Long,
            Set<Long>> grants = botCommandRobotRoleRepository.findEnabledInstanceGrants().stream()
                .collect(Collectors.groupingBy(BotCommandInstanceGrantDTO::commandId,
                    Collectors.mapping(BotCommandInstanceGrantDTO::instanceId, Collectors.toSet())));
        Map<Long, Set<Long>> roles =
            botCommandRoleRepository.findAll().stream().collect(Collectors.groupingBy(BotCommandRole::getCommandId,
                Collectors.mapping(BotCommandRole::getRoleId, Collectors.toSet())));
        Map<Long, BotCommandCost> costs = botCommandCostRepository.findAll().stream()
            .collect(Collectors.toMap(BotCommandCost::getCommandId, Function.identity()));
        Map<Long, CommandPolicyDTO> policies = new HashMap<>();
        for (BotCommand command : commands) {
            Long id = command.getId();
            BotCommandCost cost = costs.get(id);
            CommandCostConfigurationDTO points =
                cost == null ? CommandCostConfigurationDTO.free() : new CommandCostConfigurationDTO(cost.isEnabled(),
                    cost.getCostPoints(), cost.isRewardEnabled(), cost.getRewardPoints());
            policies.put(id,
                new CommandPolicyDTO(true, configured.contains(id), grants.getOrDefault(id, Set.of()),
                    roles.getOrDefault(id, Set.of()), command.getGroupRoleRequired(), command.isMemberRecordRequired(),
                    points));
        }
        return policies;
    }

    /**
     * 按命令标识批量加载触发词。
     *
     * @return 按键组织的列表映射
     */
    private Map<Long, List<CommandTrigger>> triggersByCommand() {
        Map<Long, List<CommandTrigger>> result = new HashMap<>();
        // 仅保持别名展示顺序。首选入口由命令配置独立决定。
        List<BotCommandAlias> aliases =
            botCommandAliasRepository.findAll().stream().sorted(Comparator.comparing(BotCommandAlias::getId)).toList();
        for (BotCommandAlias alias : aliases) {
            result.computeIfAbsent(alias.getCommandId(), ignored -> new ArrayList<>())
                .add(new CommandTrigger(alias.getAliasName(), alias.getBoundaryPolicy()));
        }
        return result;
    }

}
