package com.nnm.bot.core.group.service;

import com.nnm.bot.core.group.constant.GroupPointConstants.TransactionType;
import com.nnm.bot.common.validation.BusinessAssert;
import com.nnm.bot.core.group.constant.GroupPointConstants.PointErrorCode;
import com.nnm.bot.common.error.BusinessException;
import cn.hutool.core.util.ObjUtil;
import com.nnm.bot.core.messaging.model.BotMessageContext;
import com.nnm.bot.core.plugin.api.CommandCostConfigurationDTO;
import com.nnm.bot.core.plugin.api.CommandCostGuard;
import com.nnm.bot.core.plugin.api.CommandCostReservationDTO;
import com.nnm.bot.core.plugin.api.CommandDescriptor;
import com.nnm.bot.core.plugin.api.CommandResult;
import com.nnm.bot.core.group.domain.BotGroupMember;
import com.nnm.bot.core.group.pojo.dto.PointChangeResultDTO;
import com.nnm.bot.core.group.pojo.dto.PointOperationDTO;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * 群组命令积分守卫，扣费及奖励加入命令业务事务。
 */
@Component
public class GroupCommandCostGuard implements CommandCostGuard {

    @Resource
    private BotGroupCommandContextResolver groupContextResolver;
    @Resource
    private BotGroupMemberIdentityResolver memberIdentityResolver;
    @Resource
    private PointAccountService pointAccountService;
    @Resource
    private CommandPointPolicy commandPointPolicy;

    @Override
    public void checkPreparation(BotMessageContext context, CommandDescriptor descriptor,
        CommandCostConfigurationDTO cost) {
        if (!cost.active())
            return;
        long groupId = requireGroup(context).group().getId();
        BotGroupMember member = requirePointMember(groupId, context);
        if (cost.chargeable() && !(cost.rewardable() && commandPointPolicy.allowsRepeatedReward(descriptor))) {
            if (member.getPoints() < cost.costPoints())
                throw new BusinessException(PointErrorCode.INSUFFICIENT_POINTS,
                    PointErrorCode.INSUFFICIENT_POINTS.getMessage().formatted(cost.costPoints()));
        }
    }

    @Override
    @Transactional
    public CommandCostReservationDTO reserve(BotMessageContext context, CommandDescriptor descriptor,
        CommandCostConfigurationDTO cost) {
        if (!cost.active()) {
            return CommandCostReservationDTO.none();
        }
        long groupId = requireGroup(context).group().getId();
        BotGroupMember member = requirePointMember(groupId, context);

        String costKey = cost.chargeable()
            ? commandPointPolicy.costIdempotencyKey(context, descriptor, groupId, member.getId()) : null;
        String rewardKey = cost.rewardable()
            ? commandPointPolicy.rewardIdempotencyKey(context, descriptor, groupId, member.getId()) : null;
        boolean repeatedReward = exists(rewardKey);
        if (exists(costKey) || (repeatedReward && !commandPointPolicy.allowsRepeatedReward(descriptor))) {
            return denied("该消息已经处理过");
        }

        boolean skipRepeatedRewardCost = repeatedReward && commandPointPolicy.allowsRepeatedReward(descriptor);
        if (cost.chargeable() && !skipRepeatedRewardCost) {
            PointChangeResultDTO spendResult = pointAccountService.spend(new PointOperationDTO(groupId, member.getId(),
                descriptor.code(), TransactionType.COMMAND_COST, cost.costPoints(), costKey, "命令积分消耗"));
            if (!spendResult.allowed()) {
                return denied(spendResult.message());
            }
            if (!spendResult.applied()) {
                return denied("该消息已经处理过");
            }
        }
        return CommandCostReservationDTO.approved(cost.rewardPoints(), rewardKey);
    }

    private BotGroupMember requirePointMember(long groupId, BotMessageContext context) {
        BotGroupMember member =
            memberIdentityResolver.findByPlatformIdentity(groupId, context.platform(), context.senderId())
                .orElseThrow(() -> new BusinessException(PointErrorCode.ACCOUNT_NOT_FOUND));
        BusinessAssert.isTrue(member.isEnabled(), PointErrorCode.ACCOUNT_UNAVAILABLE);
        return member;
    }

    private BotGroupCommandContext requireGroup(BotMessageContext context) {
        BusinessAssert.isTrue(context.isGroupMessage(), PointErrorCode.COMMAND_GROUP_REQUIRED);
        return groupContextResolver.resolve(context)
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
        BotGroupCommandContext groupContext = groupContextResolver.resolve(context).orElse(null);
        if (ObjUtil.isNull(groupContext)) {
            throw new BusinessException(PointErrorCode.GROUP_UNAVAILABLE_AFTER_COMMAND);
        }
        BotGroupMember member = memberIdentityResolver
            .findByPlatformIdentity(groupContext.group().getId(), context.platform(), context.senderId())
            .filter(BotGroupMember::isEnabled)
            .orElseThrow(() -> new BusinessException(PointErrorCode.MEMBER_UNAVAILABLE_AFTER_COMMAND));
        PointChangeResultDTO change =
            pointAccountService.earn(commandPointPolicy.rewardOperation(groupContext.group().getId(), member.getId(),
                descriptor, reservation.rewardPoints(), reservation.rewardReference()));
        return commandPointPolicy.completeReward(descriptor, result, change);
    }

    private CommandCostReservationDTO denied(String reason) {
        return CommandCostReservationDTO.denied(reason);
    }

    private boolean exists(String idempotencyKey) {
        return pointAccountService.existsByIdempotencyKey(idempotencyKey);
    }

}
