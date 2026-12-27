package com.nnm.bot.core.group.service.impl;

import cn.hutool.core.text.CharSequenceUtil;
import com.nnm.bot.common.error.BusinessException;
import com.nnm.bot.common.error.SystemException;
import com.nnm.bot.core.group.constant.GroupPointConstants.PointErrorCode;
import com.nnm.bot.core.group.constant.GroupPointConstants.TransactionType;
import com.nnm.bot.core.group.domain.BotGroupMember;
import com.nnm.bot.core.group.domain.RecentOperationKeys;
import com.nnm.bot.core.group.pojo.dto.PointBalanceDTO;
import com.nnm.bot.core.group.pojo.dto.PointChangeResultDTO;
import com.nnm.bot.core.group.pojo.dto.PointOperationDTO;
import com.nnm.bot.core.group.repository.BotGroupMemberRepository;
import com.nnm.bot.core.group.service.CanonicalMemberResolver;
import com.nnm.bot.core.group.service.CommandPointPolicy;
import com.nnm.bot.core.group.service.PointAccountService;
import jakarta.annotation.Resource;
import jakarta.persistence.EntityManager;
import java.time.LocalDate;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import static com.nnm.bot.core.group.constant.GroupPointConstants.SIGN_IN_COINS;

/** 数据库积分账户实现，所有余额变更都在短事务内持锁完成。 */
@Service
public class PointAccountServiceImpl implements PointAccountService {

    @Resource
    private BotGroupMemberRepository botGroupMemberRepository;
    @Resource
    private EntityManager entityManager;
    @Resource
    private CanonicalMemberResolver canonicalMemberResolver;

    /**
     * 获得积分。行锁内检查近期摘要和签到日，成功后同步累计收入。
     *
     * @param operation 操作
     * @return 积分变化结果
     */
    @Override
    @Transactional
    public PointChangeResultDTO earn(PointOperationDTO operation) {
        BotGroupMember member = lockedMember(operation.groupId(), operation.memberId());
        if (RecentOperationKeys.contains(member.getRecentPointKeys(), operation.idempotencyKey()))
            return PointChangeResultDTO.repeated(snapshot(member));
        if (!member.isEnabled())
            throw new BusinessException(PointErrorCode.ACCOUNT_UNAVAILABLE);
        // 日签到独立于近期去重窗口，避免高频消费淘汰当天的签到键。
        if (operation.transactionType() == TransactionType.SIGN_IN) {
            LocalDate today = LocalDate.now(CommandPointPolicy.BUSINESS_ZONE);
            if (today.equals(member.getLastSignIn()))
                return PointChangeResultDTO.repeated(snapshot(member));
            member.setLastSignIn(today);
            member.setCoins(Math.addExact(member.getCoins(), SIGN_IN_COINS));
            member.setSignInDays(Math.incrementExact(member.getSignInDays()));
        }
        long points = Math.addExact(member.getPoints(), operation.amount());
        member.setPoints(points);
        member.setTotalEarned(Math.addExact(member.getTotalEarned(), operation.amount()));
        return remember(member, operation.idempotencyKey());
    }

    /**
     * 扣除积分。余额不足时不占用去重窗口。
     *
     * @param operation 操作
     * @return 积分变化结果
     */
    @Override
    @Transactional
    public PointChangeResultDTO spend(PointOperationDTO operation) {
        BotGroupMember member = lockedMember(operation.groupId(), operation.memberId());
        if (RecentOperationKeys.contains(member.getRecentPointKeys(), operation.idempotencyKey()))
            return PointChangeResultDTO.repeated(snapshot(member));
        if (!member.isEnabled())
            throw new BusinessException(PointErrorCode.ACCOUNT_UNAVAILABLE);
        if (member.getPoints() < operation.amount()) {
            return PointChangeResultDTO.denied(
                PointErrorCode.INSUFFICIENT_POINTS.getMessage().formatted(operation.amount()), snapshot(member));
        }
        member.setPoints(member.getPoints() - operation.amount());
        member.setTotalSpent(Math.addExact(member.getTotalSpent(), operation.amount()));
        return remember(member, operation.idempotencyKey());
    }

    /**
     * 将余额调整到指定值，即使余额未变也记录本次去重摘要。
     *
     * @param groupId 群组标识
     * @param memberId 群成员标识
     * @param targetPoints 目标积分
     * @param idempotencyKey 幂等键
     * @return 积分变化结果
     */
    @Override
    @Transactional
    public PointChangeResultDTO adjust(long groupId, long memberId, long targetPoints, String idempotencyKey) {
        if (groupId <= 0 || memberId <= 0) {
            throw new BusinessException(PointErrorCode.ACCOUNT_ID_INVALID);
        }
        if (targetPoints < 0) {
            throw new BusinessException(PointErrorCode.BALANCE_INVALID);
        }
        String normalizedIdempotencyKey = requireText(idempotencyKey);
        BotGroupMember member = lockedMember(groupId, memberId);
        if (RecentOperationKeys.contains(member.getRecentPointKeys(), normalizedIdempotencyKey))
            return PointChangeResultDTO.repeated(snapshot(member));
        long amount = Math.subtractExact(targetPoints, member.getPoints());
        if (amount > 0) {
            member.setTotalEarned(Math.addExact(member.getTotalEarned(), amount));
        } else {
            member.setTotalSpent(Math.addExact(member.getTotalSpent(), Math.abs(amount)));
        }
        member.setPoints(targetPoints);
        return remember(member, normalizedIdempotencyKey);
    }

    /** 余额与去重摘要由同一行锁保护，事务回滚时两者都不生效。 */
    private PointChangeResultDTO remember(BotGroupMember member, String key) {
        member.setRecentPointKeys(RecentOperationKeys.add(member.getRecentPointKeys(), key));
        botGroupMemberRepository.save(member);
        return PointChangeResultDTO.applied(snapshot(member));
    }

    /** 直接读取累计值，不保留逐次签到明细。 */
    @Override
    public long countSignInDays(long groupId, long memberId) {
        return botGroupMemberRepository.findById(canonicalMemberId(groupId, memberId))
            .filter(member -> member.getGroupId().equals(groupId)).map(BotGroupMember::getSignInDays).orElse(0L);
    }

    /**
     * 返回余额。
     *
     * @param groupId 群组标识
     * @param memberId 群成员标识
     * @return 匹配到的结果，找不到时为空
     */
    @Override
    public Optional<PointBalanceDTO> balance(long groupId, long memberId) {
        memberId = canonicalMemberId(groupId, memberId);
        return botGroupMemberRepository.findById(memberId).filter(member -> member.getGroupId().equals(groupId))
            .map(this::snapshot);
    }

    /**
     * 锁定合并后的有效成员账户，刷新等待行锁前已经加载的余额。
     *
     * @param groupId 群组标识
     * @param memberId 群成员标识
     * @return 机器人业务群成员
     */
    private BotGroupMember lockedMember(long groupId, long memberId) {
        long canonical = canonicalMemberId(groupId, memberId);
        for (int attempt = 0; attempt < CanonicalMemberResolver.MAX_RESOLUTION_DEPTH; attempt++) {
            Optional<Long> lockedId = botGroupMemberRepository.lockIdByIdAndGroupId(canonical, groupId);
            if (lockedId.isPresent()) {
                // 先以标量查询取锁，再刷新旧实体，避免锁查询自身触发一级缓存版本冲突。
                BotGroupMember member = botGroupMemberRepository.findById(lockedId.get())
                    .orElseThrow(() -> new SystemException(PointErrorCode.LEDGER_INCONSISTENT, "已锁定的积分账户不存在"));
                entityManager.refresh(member);
                return member;
            }
            // 合并可在解析身份与取行锁之间提交；此时沿已提交别名重取目标行。
            long next = canonicalMemberId(groupId, canonical);
            if (next == canonical)
                throw new BusinessException(PointErrorCode.ACCOUNT_NOT_FOUND);
            canonical = next;
        }
        throw new SystemException(PointErrorCode.LEDGER_INCONSISTENT, "积分账户合并链持续变化");
    }

    /**
     * 查找渠道成员对应的统一积分账户成员标识。
     *
     * @param groupId 群组标识
     * @param memberId 群成员标识
     * @return 规范群成员标识
     */
    private long canonicalMemberId(long groupId, long memberId) {
        return canonicalMemberResolver.resolve(groupId, memberId);
    }

    /**
     * 返回快照。
     *
     * @param member 成员
     * @return 积分余额
     */
    private PointBalanceDTO snapshot(BotGroupMember member) {
        return new PointBalanceDTO(member.getPoints(), member.getTotalEarned(), member.getTotalSpent(),
            member.getCoins());
    }

    /**
     * 校验必需的文本。
     *
     * @param value 接受本次校验或规范化的值
     * @return 必需文本文本
     */
    private String requireText(String value) {
        if (CharSequenceUtil.isBlank(value)) {
            throw new BusinessException(PointErrorCode.IDEMPOTENCY_KEY_REQUIRED);
        }
        return CharSequenceUtil.trim(value);
    }
}
