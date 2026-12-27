package com.nnm.bot.admin.service.bot.command.impl;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.util.StrUtil;
import com.nnm.bot.admin.pojo.entity.system.SysUser;
import com.nnm.bot.admin.repository.system.SysUserRepository;
import com.nnm.bot.admin.service.auth.RbacAccountService;
import com.nnm.bot.core.channel.constant.BotPlatform;
import com.nnm.bot.core.channel.port.BotInstanceCommandCapability;
import com.nnm.bot.core.channel.port.BotChannelInstanceIdentityResolver;
import com.nnm.bot.core.group.constant.BotGroupErrorCode;
import com.nnm.bot.core.group.constant.GroupPointConstants.PointErrorCode;
import com.nnm.bot.core.group.domain.BotGroupMember;
import com.nnm.bot.core.group.service.BotGroupCommandContext;
import com.nnm.bot.core.group.service.BotGroupCommandContextResolver;
import com.nnm.bot.core.group.service.BotGroupMemberIdentityResolver;
import com.nnm.bot.core.messaging.constant.BotMessageConstants.SenderGroupRole;
import com.nnm.bot.core.messaging.model.BotMessageContext;
import com.nnm.bot.core.plugin.api.CommandAccessDecision;
import com.nnm.bot.core.plugin.api.CommandAccessPolicy;
import com.nnm.bot.core.plugin.api.CommandDescriptor;
import com.nnm.bot.core.plugin.api.CommandExecutionConfigurationDTO;
import com.nnm.bot.core.plugin.api.CommandPolicyDTO;
import com.nnm.bot.core.plugin.constant.CommandExecutionConstants.CommandErrorCode;
import com.nnm.bot.core.plugin.constant.SystemCommandCodes;
import com.nnm.bot.core.plugin.registry.CommandRegistry;
import com.nnm.bot.core.plugin.registry.RuntimeCommand;
import jakarta.annotation.Resource;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.Set;
import org.springframework.stereotype.Service;

/**
 * 命令执行权限策略。
 *
 * <p>
 * 机器人能力角色、系统角色和逻辑群组角色是三套独立关系： 能力角色决定机器人能不能提供命令，系统角色和群组角色决定当前用户能不能使用命令。
 * </p>
 */
@Service
public class DatabaseCommandAccessPolicy implements CommandAccessPolicy, BotInstanceCommandCapability {

    /** 与管理端共用账号、角色和权限的启用状态。 */
    @Resource
    private RbacAccountService rbacAccountService;
    /** 回复准备期间命令配置可能变化，发送前按命令码取得最新快照。 */
    @Resource
    private CommandRegistry commandRegistry;
    /** 根据群成员 QQ 号读取启用的后台用户及系统角色。 */
    @Resource
    private SysUserRepository sysUserRepository;
    /** 将消息的机器人账号映射为受管实例。 */
    @Resource
    private BotChannelInstanceIdentityResolver botChannelInstanceIdentityResolver;
    /** 解析消息所属的逻辑群及其配置。 */
    @Resource
    private BotGroupCommandContextResolver botGroupCommandContextResolver;
    /** 通过渠道身份匹配命令发起人的成员记录。 */
    @Resource
    private BotGroupMemberIdentityResolver botGroupMemberIdentityResolver;

    /**
     * 判断当前渠道、机器人实例和用户角色是否允许执行命令。
     *
     * @param context 当前操作使用的机器人消息上下文
     * @param descriptor 描述符
     * @param configuration 配置
     * @return 命令访问判定结果
     */
    @Override
    public CommandAccessDecision check(BotMessageContext context, CommandDescriptor descriptor,
        CommandExecutionConfigurationDTO configuration) {
        CommandPolicyDTO commandPolicy = configuration.policy();
        if (isBindingCommand(descriptor)
            && (!context.isGroupMessage() || context.platform() != BotPlatform.QQ_OFFICIAL)) {
            return CommandAccessDecision.denied("绑定仅在 QQ 官方群聊中使用");
        }
        if (!configuration.enabled())
            return CommandAccessDecision.denied("当前命令已停用");
        // 普通渠道按机器人分工。MCP 已在工具入口校验白名单，仍受同一命令配置和本人权限约束。
        if (context.isMcpCommand()) {
            if (!commandPolicy.configured())
                return CommandAccessDecision.denied("当前命令未完成数据库配置");
        } else {
            CommandAccessDecision instanceDecision =
                checkBotInstance(context.platform(), context.botAccountId(), commandPolicy);
            if (!instanceDecision.allowed())
                return instanceDecision;
        }

        CommandAccessDecision groupDecision = checkGroupRole(context, commandPolicy.groupRoleRequired());
        if (!groupDecision.allowed()) {
            return groupDecision;
        }
        boolean requiresSystemRole = !CollUtil.isEmpty(commandPolicy.systemRoleIds());
        String permission = commandRegistry.maintenancePermission(descriptor.code());
        boolean maintenance = StrUtil.isNotBlank(permission);
        // 一次操作包含预览和确认两条命令，禁止配置成可扣费或可刷奖励的入口。
        if (maintenance && commandPolicy.cost().active())
            return CommandAccessDecision.denied(CommandErrorCode.MAINTENANCE_POINTS_INVALID);
        boolean memberRequired = maintenance || commandPolicy.memberRecordRequired();
        if (!memberRequired && !requiresSystemRole) {
            return CommandAccessDecision.permit();
        }
        if (!context.isGroupMessage()) {
            return CommandAccessDecision.denied("该命令只能在群组作用域中使用");
        }
        if (!memberRequired && context.platform() == BotPlatform.ONEBOT) {
            return checkSystemRole(context.senderId(), commandPolicy.systemRoleIds());
        }
        Optional<BotGroupCommandContext> group = botGroupCommandContextResolver.resolve(context);
        BotGroupMember member = null;
        if (memberRequired) {
            if (group.isEmpty())
                return CommandAccessDecision.denied(PointErrorCode.COMMAND_GROUP_UNBOUND);
            member = botGroupMemberIdentityResolver
                .findByPlatformIdentity(group.get().group().getId(), context.platform(), context.senderId())
                .orElse(null);
            Optional<BotGroupErrorCode> error =
                BotGroupMemberIdentityResolver.memberAccessError(context.platform(), member);
            if (error.isPresent())
                return CommandAccessDecision.denied(error.get());
        }
        // 在读取附件前和执行前，普通机器人与 MCP 都通过当前绑定核对后台权限。
        if (maintenance && !rbacAccountService
            .hasPermissionForBoundQq(BotGroupMemberIdentityResolver.verifiedQqId(context, member), permission))
            return CommandAccessDecision.denied(CommandErrorCode.MAINTENANCE_PERMISSION_REQUIRED);
        if (!requiresSystemRole) {
            return CommandAccessDecision.permit();
        }
        String qqNumber = resolveSystemIdentity(context, group, member);
        return checkSystemRole(qqNumber, commandPolicy.systemRoleIds());
    }

    /** 出站只复查命令与实例授权，不借用另一个平台的用户身份。 */
    @Override
    public boolean canHandle(BotPlatform platform, String botAccountId, String commandCode) {
        if (SystemCommandCodes.BIND.equals(commandCode) && platform != BotPlatform.QQ_OFFICIAL)
            return false;
        return commandRegistry.command(commandCode).map(RuntimeCommand::configuration)
            .filter(CommandExecutionConfigurationDTO::enabled)
            .map(configuration -> checkBotInstance(platform, botAccountId, configuration.policy()).allowed())
            .orElse(false);
    }

    /**
     * 按当前机器人配置校验实例能力与角色限制。
     *
     * @param platform 平台
     * @param botAccountId 机器人账号标识
     * @param policy 策略
     * @return 命令访问判定结果
     */
    private CommandAccessDecision checkBotInstance(BotPlatform platform, String botAccountId, CommandPolicyDTO policy) {
        if (!policy.configured())
            return CommandAccessDecision.denied("当前命令未完成数据库配置");
        if (!policy.robotRolesConfigured())
            return CommandAccessDecision.denied("当前命令未配置机器人能力角色");
        OptionalLong instanceId = botChannelInstanceIdentityResolver.resolveId(platform, botAccountId);
        if (instanceId.isPresent() && policy.capableInstanceIds().contains(instanceId.getAsLong()))
            return CommandAccessDecision.permit();
        return CommandAccessDecision.denied(instanceId.isEmpty() ? "当前机器人实例不存在" : "当前机器人未绑定该命令能力");
    }

    /**
     * 校验系统角色。
     *
     * @param qqNumber QQ 号码
     * @param requiredRoleIds 必需的角色标识集合
     * @return 命令访问判定结果
     */
    private CommandAccessDecision checkSystemRole(String qqNumber, Set<Long> requiredRoleIds) {
        Optional<SysUser> user =
            ObjUtil.isNull(qqNumber) ? Optional.empty() : sysUserRepository.findWithRolesByQqNumber(qqNumber);
        if (user.isEmpty() || !user.get().isEnabled()) {
            return CommandAccessDecision.denied("当前平台身份未绑定启用的系统用户");
        }
        boolean allowed =
            user.get().getRoles().stream().anyMatch(role -> role.isEnabled() && requiredRoleIds.contains(role.getId()));
        return allowed ? CommandAccessDecision.permit() : CommandAccessDecision.denied("当前系统用户没有该命令所需角色");
    }

    /**
     * 解析系统角色校验使用的 QQ 身份。OneBot 直接使用消息发送者，QQ 官方消息使用已绑定的 QQ 号。
     *
     * @param botMessageContext 当前消息上下文。
     * @param group 当前逻辑群组。
     * @param member 已解析的可用成员记录。
     * @return 用于查询管理端用户的 QQ 号，无法解析时返回 {@code null}。
     */
    private String resolveSystemIdentity(BotMessageContext botMessageContext, Optional<BotGroupCommandContext> group,
        BotGroupMember member) {
        if (botMessageContext.platform() == BotPlatform.ONEBOT) {
            return botMessageContext.senderId();
        }
        if (ObjUtil.isNotNull(member)) {
            return member.getQqId();
        }
        return group.flatMap(value -> botGroupMemberIdentityResolver.findByPlatformIdentity(value.group().getId(),
            botMessageContext.platform(), botMessageContext.senderId())).map(BotGroupMember::getQqId).orElse(null);
    }

    /**
     * 校验群内角色。
     *
     * @param context 当前操作使用的机器人消息上下文
     * @param requiredRole 必需的角色
     * @return 命令访问判定结果
     */
    private CommandAccessDecision checkGroupRole(BotMessageContext context, String requiredRole) {
        if (StrUtil.isBlank(requiredRole)) {
            return CommandAccessDecision.permit();
        }
        if (!context.isGroupMessage()) {
            return CommandAccessDecision.denied("该命令只能在群组作用域中使用");
        }
        SenderGroupRole required = SenderGroupRole.valueOf(requiredRole);
        SenderGroupRole senderGroupRole = context.senderGroupRole();
        boolean allowed =
            senderGroupRole != null && (required == SenderGroupRole.MEMBER || senderGroupRole == SenderGroupRole.OWNER
                || required == SenderGroupRole.ADMIN && senderGroupRole == SenderGroupRole.ADMIN);
        return allowed ? CommandAccessDecision.permit() : CommandAccessDecision.denied("当前群组成员没有该命令所需角色");
    }

    /**
     * 判断输入是否对应尚未绑定时可用的绑定命令。
     *
     * @param descriptor 描述符
     * @return 输入是否对应尚未绑定时可用的绑定命令
     */
    private boolean isBindingCommand(CommandDescriptor descriptor) {
        return SystemCommandCodes.BIND.equals(descriptor.code());
    }
}
