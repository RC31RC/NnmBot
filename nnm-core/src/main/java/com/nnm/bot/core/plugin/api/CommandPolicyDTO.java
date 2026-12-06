package com.nnm.bot.core.plugin.api;

import cn.hutool.core.util.StrUtil;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;

/** 命令配置快照中的能力、角色门槛和积分规则。用户角色和余额在执行时读取。 */
public record CommandPolicyDTO(boolean configured, boolean robotRolesConfigured, Set<Long> capableInstanceIds,
    Set<Long> systemRoleIds, String groupRoleRequired, boolean memberRecordRequired, CommandCostConfigurationDTO cost) {

    public static final CommandPolicyDTO UNCONFIGURED =
        new CommandPolicyDTO(false, false, Set.of(), Set.of(), "", false, CommandCostConfigurationDTO.free());

    /**
     * 构造命令策略DTO，校验其输入约束。
     *
     * @param configured {@code configured}
     * @param robotRolesConfigured 机器人角色集合{@code Configured}
     * @param capableInstanceIds {@code capable}实例标识集合
     * @param systemRoleIds 系统角色标识集合
     * @param groupRoleRequired 群内角色必需的
     * @param memberRecordRequired 成员记录必需的
     * @param cost 消耗积分
     */
    public CommandPolicyDTO {
        capableInstanceIds = Set.copyOf(capableInstanceIds);
        systemRoleIds = Set.copyOf(systemRoleIds);
        groupRoleRequired = StrUtil.trimToEmpty(groupRoleRequired).toUpperCase(Locale.ROOT);
        Objects.requireNonNull(cost, "命令积分规则不能为空");
    }
}
