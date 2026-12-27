package com.nnm.bot.core.group.service;

import com.nnm.bot.common.error.BusinessException;
import com.nnm.bot.common.error.SystemException;
import com.nnm.bot.core.channel.constant.BotPlatform;
import com.nnm.bot.core.group.constant.BotGroupErrorCode;
import com.nnm.bot.core.group.domain.BotGroup;
import com.nnm.bot.core.group.domain.BotGroupMember;
import com.nnm.bot.core.group.port.BotGroupMemberIdentityAdapters;
import com.nnm.bot.core.group.repository.BotGroupRepository;
import com.nnm.bot.core.messaging.model.BotMessageContext;
import jakarta.annotation.Resource;
import java.util.Optional;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** 将渠道消息身份解析为逻辑群组成员。 */
@Component
public class BotGroupMemberIdentityResolver {

    /** 存储渠道身份和对应逻辑成员。 */
    @Resource
    private BotGroupMemberService botGroupMemberService;
    /** 序列化同群中可能创建或变更渠道身份的事务。 */
    @Resource
    private BotGroupRepository botGroupRepository;
    @Resource
    private BotGroupMemberIdentityAdapters botGroupMemberIdentityAdapters = BotGroupMemberIdentityAdapters.defaults();
    @Resource
    private CanonicalMemberResolver canonicalMemberResolver;

    /**
     * 按上下文查找机器人业务群成员身份解析器。
     *
     * @param groupId 群组标识
     * @param botMessageContext 机器人消息上下文
     * @return 匹配到的结果，找不到时为空
     */
    public Optional<BotGroupMember> findByContext(Long groupId, BotMessageContext botMessageContext) {
        if (botMessageContext.execution() != null && botMessageContext.execution().groupView() != null
            && botMessageContext.execution().groupView().id() == groupId) {
            return Optional.ofNullable(botMessageContext.execution().member()).map(member -> member.entity());
        }
        return this.findByPlatformIdentity(groupId, botMessageContext.platform(), botMessageContext.senderId());
    }

    /**
     * 按可信平台身份读取逻辑成员与合并后的主记录。
     *
     * @param groupId 当前逻辑群组
     * @param platform 提供身份的渠道
     * @param identity 渠道提供的 QQ 号或群成员 OpenID
     * @return 已登记的成员记录，业务调用方按需检查启用与绑定状态
     */
    public Optional<BotGroupMember> findByPlatformIdentity(Long groupId, BotPlatform platform, String identity) {
        return botGroupMemberIdentityAdapters.find(botGroupMemberService, groupId, platform, identity)
            .map(member -> resolveCanonical(groupId, member));
    }

    /**
     * 写入渠道身份前锁定所在逻辑群组，直到调用方事务完成。
     *
     * @param groupId 当前逻辑群组
     * @return 加锁后的当前群组记录
     * @throws BusinessException 群组已删除
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public BotGroup lockForIdentityWrite(long groupId) {
        return botGroupRepository.lockMemberIdentities(groupId)
            .orElseThrow(() -> new BusinessException(BotGroupErrorCode.MEMBER_GROUP_NOT_FOUND));
    }

    /**
     * 为已通过来源校验的群消息读取启用成员。群消息本身提供当前发送者身份，避开滞后的入退群事件状态。 QQ 官方消息的 OpenID 需要关联已绑定的 QQ 号。
     *
     * @param groupId 逻辑群组
     * @param context 原入站消息
     * @return 可使用成员功能的逻辑群组成员
     */
    public Optional<BotGroupMember> findEligibleMember(long groupId, BotMessageContext context) {
        return findByPlatformIdentity(groupId, context.platform(), context.senderId())
            .filter(member -> memberAccessError(context.platform(), member).isEmpty());
    }

    /** OneBot 只认本人的 QQ，官方消息必须由已绑定的 OpenID 解析出同一个成员。 */
    public static String verifiedQqId(BotMessageContext context, BotGroupMember member) {
        if (member == null || !member.isEnabled())
            return null;
        if (context.platform() == BotPlatform.ONEBOT && context.senderId().equals(member.getQqId()))
            return member.getQqId();
        if (context.platform() == BotPlatform.QQ_OFFICIAL && member.hasQqBinding()
            && context.senderId().equals(member.getMemberOpenid()))
            return member.getQqId();
        return null;
    }

    /** 统一判定成员门槛。QQ 官方只有 OpenID 时仍需引导绑定，停用成员不得重新绑定。 */
    public static Optional<BotGroupErrorCode> memberAccessError(BotPlatform platform, BotGroupMember member) {
        if (member != null && !member.isEnabled())
            return Optional.of(BotGroupErrorCode.MEMBER_DISABLED);
        if (platform == BotPlatform.QQ_OFFICIAL && (member == null || !member.hasQqBinding()))
            return Optional.of(BotGroupErrorCode.QQ_BINDING_REQUIRED);
        return member == null ? Optional.of(BotGroupErrorCode.MEMBER_RECORD_REQUIRED) : Optional.empty();
    }

    /**
     * 读取积分和订阅等业务需要的现有成员记录。
     *
     * @param groupId 逻辑群组
     * @param context 原入站消息
     * @return 当前可用的成员
     * @throws BusinessException 当前没有可用的成员绑定信息
     */
    public BotGroupMember requireMember(long groupId, BotMessageContext context) {
        BotGroupMember member = findByPlatformIdentity(groupId, context.platform(), context.senderId()).orElse(null);
        Optional<BotGroupErrorCode> error = memberAccessError(context.platform(), member);
        if (error.isPresent())
            throw new BusinessException(error.get());
        return member;
    }

    /**
     * 计算或读取规范群成员标识。
     *
     * @param groupId 群组标识
     * @param memberId 群成员标识
     * @return 规范群成员标识
     */
    public long canonicalMemberId(long groupId, long memberId) {
        return canonicalMemberResolver.resolve(groupId, memberId);
    }

    /**
     * 解析规范。
     *
     * @param groupId 群组标识
     * @param member 成员
     * @return 机器人业务群成员
     */
    private BotGroupMember resolveCanonical(long groupId, BotGroupMember member) {
        if (member.getId() == null) {
            return member;
        }
        long canonicalId = canonicalMemberId(groupId, member.getId());
        if (canonicalId == member.getId()) {
            return member;
        }
        return botGroupMemberService.findMember(canonicalId).filter(target -> target.getGroupId().equals(groupId))
            .orElseThrow(() -> new SystemException(BotGroupErrorCode.MEMBER_MERGE_INCONSISTENT, "成员合并目标不存在或不属于当前群组"));
    }
}
