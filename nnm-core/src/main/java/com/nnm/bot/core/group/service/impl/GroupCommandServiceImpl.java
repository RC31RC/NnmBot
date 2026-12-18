package com.nnm.bot.core.group.service.impl;

import com.nnm.bot.core.group.constant.BotGroupErrorCode;
import com.nnm.bot.core.group.constant.GroupPointConstants.PointErrorCode;
import com.nnm.bot.common.error.SystemException;

import com.nnm.bot.common.error.BusinessException;
import cn.hutool.core.util.ObjUtil;

import com.nnm.bot.core.channel.constant.BotPlatform;
import com.nnm.bot.core.messaging.model.BotMessageContext;
import com.nnm.bot.core.group.pojo.dto.GroupCommandOutcomeDTO;
import com.nnm.bot.core.group.domain.BotGroup;
import com.nnm.bot.core.group.domain.BotGroupMember;
import com.nnm.bot.core.group.repository.BotGroupMemberRepository;
import com.nnm.bot.core.group.service.BotGroupCommandContext;
import com.nnm.bot.core.group.service.BotGroupCommandContextResolver;
import com.nnm.bot.core.group.service.GroupCommandService;
import com.nnm.bot.core.group.service.BotGroupMemberIdentityResolver;
import com.nnm.bot.core.group.port.BotGroupMemberIdentityAdapters;
import com.nnm.bot.core.group.service.BotGroupMemberMergeService;
import com.nnm.bot.core.group.service.PointAccountService;
import com.nnm.bot.core.group.pojo.dto.PointBalanceDTO;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

/**
 * 群组系统命令服务。按已登记的身份结算积分并维护 QQ 官方成员绑定。
 */
@Service
public class GroupCommandServiceImpl implements GroupCommandService {

    @Resource
    private BotGroupCommandContextResolver botGroupCommandContextResolver;
    @Resource
    private BotGroupMemberRepository botGroupMemberRepository;
    @Resource
    private BotGroupMemberIdentityResolver botGroupMemberIdentityResolver;
    @Resource
    private BotGroupMemberIdentityAdapters botGroupMemberIdentityAdapters = BotGroupMemberIdentityAdapters.defaults();
    @Resource
    private PointAccountService pointAccountService;
    @Resource
    private BotGroupMemberMergeService botGroupMemberMergeService;

    /**
     * 签名在集合中。
     *
     * @param context 当前操作使用的机器人消息上下文
     * @return 组命令结果
     */
    @Override
    @Transactional
    public GroupCommandOutcomeDTO signIn(BotMessageContext context) {
        BotGroupCommandContext groupContext = resolveGroup(context);
        if (ObjUtil.isNull(groupContext)) {
            return GroupCommandOutcomeDTO.rejected("签到只能在已配置的群组中使用");
        }
        BotGroupMember member = botGroupMemberIdentityResolver.requireMember(groupContext.group().getId(), context);

        PointBalanceDTO balance = pointAccountService.balance(groupContext.group().getId(), member.getId())
            .orElseThrow(() -> new SystemException(PointErrorCode.LEDGER_INCONSISTENT, "成员存在但积分账户不存在"));
        // 签到奖励由命令积分守卫统一结算，这里只提供成员和当前账户快照。
        return GroupCommandOutcomeDTO.withBalance("当前积分：" + balance.points(), balance);
    }

    /**
     * 返回当前积分。
     *
     * @param context 当前操作使用的机器人消息上下文
     * @return 组命令结果
     */
    @Override
    public GroupCommandOutcomeDTO currentPoints(BotMessageContext context) {
        BotGroupCommandContext groupContext = resolveGroup(context);
        if (ObjUtil.isNull(groupContext)) {
            return GroupCommandOutcomeDTO.rejected("积分查询只能在已配置的群组中使用");
        }
        BotGroupMember member = botGroupMemberIdentityResolver.requireMember(groupContext.group().getId(), context);
        PointBalanceDTO balance = pointAccountService.balance(groupContext.group().getId(), member.getId())
            .orElseThrow(() -> new SystemException(PointErrorCode.LEDGER_INCONSISTENT, "成员存在但积分账户不存在"));
        return GroupCommandOutcomeDTO.withBalance("当前积分：" + balance.points(), balance);
    }

    /**
     * 绑定QQ。
     *
     * @param context 当前操作使用的机器人消息上下文
     * @param qqUserId QQ后台用户标识
     * @return 组命令结果
     */
    @Override
    @Transactional
    public GroupCommandOutcomeDTO bindQq(BotMessageContext context, String qqUserId) {
        if (!context.isGroupMessage() || context.platform() != BotPlatform.QQ_OFFICIAL) {
            return GroupCommandOutcomeDTO.rejected("请在 QQ 官方机器人所在的群聊使用绑定命令");
        }
        if (qqUserId == null || !qqUserId.matches("[0-9]{5,20}")) {
            throw new BusinessException(BotGroupErrorCode.BINDING_QQ_INVALID);
        }
        BotGroupCommandContext groupContext = resolveGroup(context);
        if (groupContext == null) {
            return GroupCommandOutcomeDTO.rejected("当前群聊尚未绑定逻辑群组");
        }
        long groupId = groupContext.group().getId();
        // 同一行锁串行化解绑与成员登记，防止旧消息恢复已清理的 AppID 身份。
        BotGroup lockedGroup = botGroupMemberIdentityResolver.lockForIdentityWrite(groupId);
        if (!lockedGroup.isEnabled() || !ObjUtil.equal(lockedGroup.getQqOfficialGroupOpenid(), context.conversationId())
            || !ObjUtil.equal(lockedGroup.getQqOfficialBotInstanceId(), groupContext.binding().getBotInstanceId())) {
            return GroupCommandOutcomeDTO.rejected("当前群聊尚未绑定逻辑群组");
        }
        BotGroupMember byOpenid =
            botGroupMemberRepository.findByGroupIdAndMemberOpenid(groupId, context.senderId()).orElse(null);
        if (byOpenid != null && !byOpenid.isEnabled()) {
            throw new BusinessException(BotGroupErrorCode.MEMBER_DISABLED);
        }
        if (byOpenid != null && byOpenid.hasQqBinding()) {
            if (qqUserId.equals(byOpenid.getQqId())) {
                return GroupCommandOutcomeDTO.accepted("当前 QQ 号已绑定");
            }
            throw new BusinessException(BotGroupErrorCode.PLATFORM_ID_ALREADY_BOUND);
        }
        BotGroupMember byQq = botGroupMemberRepository.findByGroupIdAndQqId(groupId, qqUserId).orElse(null);
        if (byQq != null && !byQq.isEnabled()) {
            throw new BusinessException(BotGroupErrorCode.MEMBER_DISABLED);
        }
        if (byQq != null && byQq.getMemberOpenid() != null && !context.senderId().equals(byQq.getMemberOpenid())) {
            throw new BusinessException(BotGroupErrorCode.QQ_ID_ALREADY_BOUND);
        }

        // 关联到已有 QQ 记录时沿用积分和订阅；两边已经建档时在同一事务合并。
        BotGroupMember member = byQq == null ? byOpenid : byQq;
        if (byQq != null && byOpenid != null && !byQq.getId().equals(byOpenid.getId())) {
            member = botGroupMemberMergeService.merge(groupId, byQq, byOpenid);
        }
        if (member == null) {
            member = newMember(groupContext.group(), context);
        }
        member.setQqId(qqUserId);
        member.setMemberOpenid(context.senderId());
        member.setQqBoundAt(LocalDateTime.now());
        botGroupMemberRepository.save(member);
        return GroupCommandOutcomeDTO.accepted("QQ 号已绑定");
    }

    /**
     * 解析组。
     *
     * @param botMessageContext 机器人消息上下文
     * @return 机器人业务群命令上下文
     */
    private BotGroupCommandContext resolveGroup(BotMessageContext botMessageContext) {
        return botGroupCommandContextResolver.resolve(botMessageContext).orElse(null);
    }

    /**
     * 返回{@code new}成员。
     *
     * @param group 组
     * @param context 当前操作使用的机器人消息上下文
     * @return 机器人业务群成员
     */
    private BotGroupMember newMember(BotGroup group, BotMessageContext context) {
        BotGroupMember member = new BotGroupMember();
        member.setGroupId(group.getId());
        botGroupMemberIdentityAdapters.assign(context.platform(), member, context.senderId());
        return member;
    }
}
