package com.nnm.bot.admin.service.bot.command.impl;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.util.StrUtil;
import com.nnm.bot.admin.pojo.entity.system.SysUser;
import com.nnm.bot.admin.repository.system.SysUserRepository;
import com.nnm.bot.core.channel.constant.BotPlatform;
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
import com.nnm.bot.core.plugin.constant.SystemCommandCodes;
import com.nnm.bot.core.plugin.registry.CommandRegistry;
import com.nnm.bot.core.plugin.registry.RuntimeCommand;
import jakarta.annotation.Resource;
import java.util.Locale;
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
public class DatabaseCommandAccessPolicy implements CommandAccessPolicy {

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
        boolean capabilityExempt = isCapabilityExempt(descriptor);
        if (isBindingCommand(descriptor)
            && (!context.isGroupMessage() || context.platform() != BotPlatform.QQ_OFFICIAL)) {
            return CommandAccessDecision.denied("绑定仅在 QQ 官方群聊中使用");
        }
        if (!commandPolicy.configured()) {
            return capabilityExempt ? CommandAccessDecision.permit() : CommandAccessDecision.denied("当前业务命令未完成数据库配置");
        }

        if (!capabilityExempt) {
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
        if (!commandPolicy.memberRecordRequired() && !requiresSystemRole) {
            return CommandAccessDecision.permit();
        }
        if (!context.isGroupMessage()) {
            return CommandAccessDecision.denied("该命令只能在群组作用域中使用");
        }
        if (!commandPolicy.memberRecordRequired() && context.platform() == BotPlatform.ONEBOT) {
            return checkSystemRole(context.senderId(), commandPolicy.systemRoleIds());
        }
        Optional<BotGroupCommandContext> group = botGroupCommandContextResolver.resolve(context);
        BotGroupMember member = null;
        if (commandPolicy.memberRecordRequired()) {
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
        if (!requiresSystemRole) {
            return CommandAccessDecision.permit();
        }
        String qqNumber = resolveSystemIdentity(context, group, member);
        return checkSystemRole(qqNumber, commandPolicy.systemRoleIds());
    }

    /**
     * 校验命令是否允许交给当前机器人实例。
     *
     * @param platform 平台
     * @param botAccountId 机器人账号标识
     * @param descriptor 描述符
     * @return 命令访问判定结果
     */
    @Override
    public CommandAccessDecision checkInstance(BotPlatform platform, String botAccountId,
        CommandDescriptor descriptor) {
        boolean capabilityExempt = isCapabilityExempt(descriptor);
        if (isBindingCommand(descriptor) && platform != BotPlatform.QQ_OFFICIAL) {
            return CommandAccessDecision.denied("绑定仅由 QQ 官方机器人处理");
        }
        return commandRegistry.command(descriptor.code()).map(RuntimeCommand::configuration)
            .filter(CommandExecutionConfigurationDTO::enabled)
            .map(configuration -> capabilityExempt ? CommandAccessDecision.permit()
                : checkBotInstance(platform, botAccountId, configuration.policy()))
            .orElseGet(() -> CommandAccessDecision.denied("当前命令已停用或未配置"));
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

    /**
     * 判断该命令是否允许在常规能力检查之外处理。
     *
     * @param descriptor 描述符
     * @return 该命令是否允许在常规能力检查之外处理
     */
    private boolean isCapabilityExempt(CommandDescriptor descriptor) {
        return SystemCommandCodes.CAPABILITY_EXEMPT.contains(descriptor.code().strip().toLowerCase(Locale.ROOT));
    }
}
