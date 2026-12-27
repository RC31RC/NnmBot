package com.nnm.bot.core.group.service;

import cn.hutool.core.util.ObjUtil;
import com.nnm.bot.common.error.BusinessException;
import com.nnm.bot.common.validation.BusinessAssert;
import com.nnm.bot.core.channel.constant.BotPlatform;
import com.nnm.bot.core.group.constant.GroupPointConstants.PointErrorCode;
import com.nnm.bot.core.group.constant.GroupPointConstants.TransactionType;
import com.nnm.bot.core.group.domain.BotGroupMember;
import com.nnm.bot.core.group.domain.RecentOperationKeys;
import com.nnm.bot.core.group.pojo.dto.PointChangeResultDTO;
import com.nnm.bot.core.group.pojo.dto.PointOperationDTO;
import com.nnm.bot.core.messaging.model.BotMessageContext;
import com.nnm.bot.core.plugin.api.CommandCostConfigurationDTO;
import com.nnm.bot.core.plugin.api.CommandCostGuard;
import com.nnm.bot.core.plugin.api.CommandCostReservationDTO;
import com.nnm.bot.core.plugin.api.CommandDescriptor;
import com.nnm.bot.core.plugin.api.CommandResult;
import com.nnm.bot.core.plugin.constant.SystemCommandCodes;
import jakarta.annotation.Resource;
import java.time.LocalDate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * 群组命令积分守卫，扣费及奖励加入命令业务事务。
 */
@Component
public class GroupCommandCostGuard implements CommandCostGuard {

    @Resource
    private BotGroupCommandContextResolver botGroupCommandContextResolver;
    @Resource
    private BotGroupMemberIdentityResolver botGroupMemberIdentityResolver;
    @Resource
    private PointAccountService pointAccountService;
    @Resource
    private CommandPointPolicy commandPointPolicy;

    /**
     * 校验消耗积分可用性。
     *
     * @param context 当前操作使用的机器人消息上下文
     * @param descriptor 描述符
     * @param cost 消耗积分
     */
    @Override
    public void checkCostAvailability(BotMessageContext context, CommandDescriptor descriptor,
        CommandCostConfigurationDTO cost) {
        if (SystemCommandCodes.FENCING.equalsIgnoreCase(descriptor.code()) || !cost.active())
            return;
        long groupId = requireGroup(context).group().getId();
        BotGroupMember member = requirePointMember(groupId, context);
        // 重复签到只返回当天的余额，即使关闭了积分奖励也不再收取签到费用。
        boolean signedToday = commandPointPolicy.isSignIn(descriptor)
            && LocalDate.now(CommandPointPolicy.BUSINESS_ZONE).equals(member.getLastSignIn());
        if (cost.chargeable() && !signedToday && member.getPoints() < cost.costPoints())
            throw new BusinessException(PointErrorCode.INSUFFICIENT_POINTS,
                PointErrorCode.INSUFFICIENT_POINTS.getMessage().formatted(cost.costPoints()));
    }

    /**
     * 返回预留。
     *
     * @param context 当前操作使用的机器人消息上下文
     * @param descriptor 描述符
     * @param cost 消耗积分
     * @return 命令消耗积分预留
     */
    @Override
    @Transactional
    public CommandCostReservationDTO reserve(BotMessageContext context, CommandDescriptor descriptor,
        CommandCostConfigurationDTO cost) {
        // 签到即使关闭积分奖励，也要按业务日结算金币。击剑只走独立的金币结算。
        boolean signIn = commandPointPolicy.isSignIn(descriptor);
        if (SystemCommandCodes.FENCING.equalsIgnoreCase(descriptor.code()) || (!signIn && !cost.active())) {
            return CommandCostReservationDTO.none();
        }
        long groupId = requireGroup(context).group().getId();
        BotGroupMember member = requirePointMember(groupId, context);

        String costKey = cost.chargeable()
            ? commandPointPolicy.costIdempotencyKey(context, descriptor, groupId, member.getId()) : null;
        String rewardKey = signIn || cost.rewardable()
            ? commandPointPolicy.rewardIdempotencyKey(context, descriptor, groupId, member.getId()) : null;
        boolean signedToday = signIn && LocalDate.now(CommandPointPolicy.BUSINESS_ZONE).equals(member.getLastSignIn());
        boolean repeatedReward = signedToday || RecentOperationKeys.contains(member.getRecentPointKeys(), rewardKey);
        if (RecentOperationKeys.contains(member.getRecentPointKeys(), costKey) || (repeatedReward && !signIn)) {
            return denied("该消息已经处理过");
        }

        boolean skipRepeatedRewardCost = repeatedReward && signIn;
        if (cost.chargeable() && !skipRepeatedRewardCost) {
            PointChangeResultDTO spendResult = pointAccountService.spend(new PointOperationDTO(groupId, member.getId(),
                TransactionType.COMMAND_COST, cost.costPoints(), costKey));
            if (!spendResult.allowed()) {
                return denied(spendResult.message());
            }
            if (!spendResult.applied()) {
                return denied("该消息已经处理过");
            }
        }
        return CommandCostReservationDTO.approved(cost.rewardable() ? cost.rewardPoints() : 0, rewardKey);
    }

    /**
     * 校验必需的积分成员。
     *
     * @param groupId 群组标识
     * @param botMessageContext 机器人消息上下文
     * @return 机器人业务群成员
     */
    private BotGroupMember requirePointMember(long groupId, BotMessageContext botMessageContext) {
        if (botMessageContext.platform() == BotPlatform.QQ_OFFICIAL)
            return botGroupMemberIdentityResolver.requireMember(groupId, botMessageContext);
        BotGroupMember member = botGroupMemberIdentityResolver
            .findByPlatformIdentity(groupId, botMessageContext.platform(), botMessageContext.senderId())
            .orElseThrow(() -> new BusinessException(PointErrorCode.ACCOUNT_NOT_FOUND));
        BusinessAssert.isTrue(member.isEnabled(), PointErrorCode.ACCOUNT_UNAVAILABLE);
        return member;
    }

    /**
     * 校验必需的组。
     *
     * @param context 当前操作使用的机器人消息上下文
     * @return 机器人业务群命令上下文
     */
    private BotGroupCommandContext requireGroup(BotMessageContext context) {
        BusinessAssert.isTrue(context.isGroupMessage(), PointErrorCode.COMMAND_GROUP_REQUIRED);
        return botGroupCommandContextResolver.resolve(context)
            .orElseThrow(() -> new BusinessException(PointErrorCode.COMMAND_GROUP_UNBOUND));
    }

    /**
     * 插件业务成功后提交奖励，并在发送前生成包含结算后余额的最终响应。
     */
    @Override
    @Transactional
    public CommandResult commit(BotMessageContext context, CommandDescriptor descriptor,
        CommandCostReservationDTO reservation, CommandResult result) {
        if (ObjUtil.isNull(reservation) || !reservation.rewarding()) {
            return result;
        }
        BotGroupCommandContext groupContext = botGroupCommandContextResolver.resolve(context).orElse(null);
        if (ObjUtil.isNull(groupContext)) {
            throw new BusinessException(PointErrorCode.GROUP_UNAVAILABLE_AFTER_COMMAND);
        }
        BotGroupMember member = botGroupMemberIdentityResolver
            .findByPlatformIdentity(groupContext.group().getId(), context.platform(), context.senderId())
            .filter(BotGroupMember::isEnabled)
            .orElseThrow(() -> new BusinessException(PointErrorCode.MEMBER_UNAVAILABLE_AFTER_COMMAND));
        PointOperationDTO reward = commandPointPolicy.rewardOperation(groupContext.group().getId(), member.getId(),
            descriptor, reservation.rewardPoints(), reservation.rewardReference());
        PointChangeResultDTO change = pointAccountService.earn(reward);
        if (reward.transactionType() != TransactionType.SIGN_IN) {
            return result;
        }
        long signInDays = pointAccountService.countSignInDays(reward.groupId(), reward.memberId());
        return commandPointPolicy.completeSignIn(result, change, signInDays, reward.amount());
    }

    /**
     * 返回已拒绝。
     *
     * @param reason 原因
     * @return 命令消耗积分预留
     */
    private CommandCostReservationDTO denied(String reason) {
        return CommandCostReservationDTO.denied(reason);
    }
}
