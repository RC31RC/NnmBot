package com.nnm.bot.core.group.service;

import cn.hutool.core.text.CharSequenceUtil;
import com.nnm.bot.common.error.BusinessException;
import com.nnm.bot.core.group.constant.BotGroupErrorCode;
import com.nnm.bot.core.group.domain.BotGroupMember;
import com.nnm.bot.core.group.domain.BotGroupMemberMerge;
import com.nnm.bot.core.group.domain.RecentOperationKeys;
import com.nnm.bot.core.group.port.BotGroupMemberMergeHandler;
import com.nnm.bot.core.group.repository.BotGroupMemberMergeRepository;
import com.nnm.bot.core.group.repository.BotGroupMemberRepository;
import jakarta.annotation.Resource;
import jakarta.persistence.EntityManager;
import java.time.LocalDateTime;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 合并同一逻辑群组中的两条成员记录，并在删除来源行前重定向所有已知引用。
 */
@Service
public class BotGroupMemberMergeService {

    @Resource
    private BotGroupMemberRepository botGroupMemberRepository;
    @Resource
    private EntityManager entityManager;
    @Resource
    private BotGroupMemberMergeRepository botGroupMemberMergeRepository;
    @Resource
    private List<BotGroupMemberMergeHandler> botGroupMemberMergeHandlers = List.of();

    /**
     * 返回合并。
     *
     * @param groupId 群组标识
     * @param botGroupMember 机器人业务群成员
     * @param source 业务输入中的机器人业务群成员
     * @return 机器人业务群成员
     */
    @Transactional
    public BotGroupMember merge(long groupId, BotGroupMember botGroupMember, BotGroupMember source) {
        if (botGroupMember.getId() == null || source.getId() == null || botGroupMember.getId().equals(source.getId())) {
            throw new BusinessException(BotGroupErrorCode.MEMBER_MERGE_IDS_INVALID);
        }
        if (!Long.valueOf(groupId).equals(botGroupMember.getGroupId())
            || !Long.valueOf(groupId).equals(source.getGroupId())) {
            throw new BusinessException(BotGroupErrorCode.MEMBER_MERGE_GROUP_INVALID);
        }

        // 所有合并按主键升序获取两行锁，避免两次反向合并形成死锁。
        BotGroupMember first = load(groupId, Math.min(botGroupMember.getId(), source.getId()));
        BotGroupMember second = load(groupId, Math.max(botGroupMember.getId(), source.getId()));
        BotGroupMember lockedTarget = first.getId().equals(botGroupMember.getId()) ? first : second;
        BotGroupMember lockedSource = first.getId().equals(source.getId()) ? first : second;
        ensureCompatible(lockedTarget, lockedSource);

        if (botGroupMemberMergeHandlers != null) {
            botGroupMemberMergeHandlers
                .forEach(handler -> handler.mergeReferences(groupId, lockedSource.getId(), lockedTarget.getId()));
        }

        // 先提交到本事务的删除语句，释放来源行上的唯一身份键，再将身份转给主行。
        botGroupMemberRepository.delete(lockedSource);
        botGroupMemberRepository.flush();
        mergeFields(lockedTarget, lockedSource);

        if (botGroupMemberMergeRepository != null) {
            BotGroupMemberMerge alias = new BotGroupMemberMerge();
            alias.setGroupId(groupId);
            alias.setSourceMemberId(lockedSource.getId());
            alias.setTargetMemberId(lockedTarget.getId());
            alias.setMergedAt(LocalDateTime.now());
            botGroupMemberMergeRepository.save(alias);
        }
        return lockedTarget;
    }

    /**
     * 加载机器人业务群成员合并。
     *
     * @param groupId 群组标识
     * @param memberId 群成员标识
     * @return 机器人业务群成员
     */
    private BotGroupMember load(long groupId, long memberId) {
        long lockedId = botGroupMemberRepository.lockIdByIdAndGroupId(memberId, groupId)
            .orElseThrow(() -> new BusinessException(BotGroupErrorCode.MEMBER_NOT_FOUND));
        BotGroupMember member = botGroupMemberRepository.findById(lockedId)
            .orElseThrow(() -> new BusinessException(BotGroupErrorCode.MEMBER_NOT_FOUND));
        entityManager.refresh(member);
        return member;
    }

    /**
     * 确认{@code Compatible}。
     *
     * @param target 当前操作使用的机器人业务群成员
     * @param source 业务输入中的机器人业务群成员
     */
    private void ensureCompatible(BotGroupMember target, BotGroupMember source) {
        if (conflicts(target.getQqId(), source.getQqId())
            || conflicts(target.getMemberOpenid(), source.getMemberOpenid())) {
            throw new BusinessException(BotGroupErrorCode.MEMBER_MERGE_IDENTITY_CONFLICT);
        }
    }

    /**
     * 检查{@code conflicts}是否满足条件。
     *
     * @param target 目标
     * @param source 来源
     * @return 检查通过时返回 true
     */
    private boolean conflicts(String target, String source) {
        return target != null && !CharSequenceUtil.isBlank(target) && source != null
            && !CharSequenceUtil.isBlank(source) && !target.equals(source);
    }

    /**
     * 合并{@code Fields}。
     *
     * @param target 当前操作使用的机器人业务群成员
     * @param source 业务输入中的机器人业务群成员
     */
    private void mergeFields(BotGroupMember target, BotGroupMember source) {
        target.setSignInDays(Math.addExact(target.getSignInDays(), source.getSignInDays()));
        if (source.getLastSignIn() != null
            && (target.getLastSignIn() == null || source.getLastSignIn().isAfter(target.getLastSignIn())))
            target.setLastSignIn(source.getLastSignIn());
        target.setRecentPointKeys(RecentOperationKeys.merge(target.getRecentPointKeys(), source.getRecentPointKeys()));
        target.setCoins(Math.addExact(target.getCoins(), source.getCoins()));
        target.setPoints(Math.addExact(target.getPoints(), source.getPoints()));
        target.setTotalEarned(Math.addExact(target.getTotalEarned(), source.getTotalEarned()));
        target.setTotalSpent(Math.addExact(target.getTotalSpent(), source.getTotalSpent()));
        target.setEnabled(target.isEnabled() && source.isEnabled());
        if (isBlank(target.getQqId()))
            target.setQqId(source.getQqId());
        if (isBlank(target.getMemberOpenid()))
            target.setMemberOpenid(source.getMemberOpenid());
        if (target.getQqBoundAt() == null
            || source.getQqBoundAt() != null && source.getQqBoundAt().isBefore(target.getQqBoundAt())) {
            target.setQqBoundAt(source.getQqBoundAt());
        }
    }

    /**
     * 判断空白是否成立。
     *
     * @param value 本次操作接收的值
     * @return 空白是否成立
     */
    private boolean isBlank(String value) {
        return value == null || CharSequenceUtil.isBlank(value);
    }
}
