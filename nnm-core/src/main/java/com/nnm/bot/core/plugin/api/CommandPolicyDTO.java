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

    public CommandPolicyDTO {
        capableInstanceIds = Set.copyOf(capableInstanceIds);
        systemRoleIds = Set.copyOf(systemRoleIds);
        groupRoleRequired = StrUtil.trimToEmpty(groupRoleRequired).toUpperCase(Locale.ROOT);
        Objects.requireNonNull(cost, "命令积分规则不能为空");
    }
}
