package com.nnm.bot.core.group.service.impl;

import cn.hutool.core.text.CharSequenceUtil;

import com.nnm.bot.common.error.BusinessException;
import com.nnm.bot.common.error.SystemException;
import com.nnm.bot.core.group.constant.GroupPointConstants.PointErrorCode;
import com.nnm.bot.core.group.constant.GroupPointConstants.TransactionType;
import com.nnm.bot.core.group.domain.BotGroupMember;
import com.nnm.bot.core.group.domain.BotGroupPointTransaction;
import com.nnm.bot.core.group.repository.BotGroupMemberRepository;
import com.nnm.bot.core.group.repository.BotGroupPointTransactionRepository;
import com.nnm.bot.core.group.service.CanonicalMemberResolver;
import com.nnm.bot.core.group.service.PointAccountService;
import com.nnm.bot.core.group.pojo.dto.PointBalanceDTO;
import com.nnm.bot.core.group.pojo.dto.PointChangeResultDTO;
import com.nnm.bot.core.group.pojo.dto.PointOperationDTO;
import jakarta.annotation.Resource;
import jakarta.persistence.EntityManager;
import java.time.LocalDateTime;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 数据库积分账户实现，所有余额变更都在短事务内持锁完成。 */
@Service
public class PointAccountServiceImpl implements PointAccountService {

    @Resource
    private BotGroupMemberRepository botGroupMemberRepository;
    @Resource
    private EntityManager entityManager;
    @Resource
    private BotGroupPointTransactionRepository botGroupPointTransactionRepository;
    @Resource
    private CanonicalMemberResolver canonicalMemberResolver;

    /**
     * 返回{@code earn}。
     *
     * @param operation 操作
     * @return 积分变化结果
     */
    @Override
    @Transactional
    public PointChangeResultDTO earn(PointOperationDTO operation) {
        BotGroupMember member = lockedMember(operation.groupId(), operation.memberId());
        // 行锁后再查流水，等待前一事务提交的重试才能看到已经落库的幂等记录。
        if (existsByIdempotencyKey(operation.idempotencyKey())) {
            return repeated(operation.idempotencyKey(), member);
        }
        if (!member.isEnabled())
            throw new BusinessException(PointErrorCode.ACCOUNT_UNAVAILABLE);
        long points = Math.addExact(member.getPoints(), operation.amount());
        member.setPoints(points);
        member.setTotalEarned(Math.addExact(member.getTotalEarned(), operation.amount()));
        botGroupMemberRepository.save(member);
        BotGroupPointTransaction transaction = saveTransaction(operation, member, operation.amount());
        return PointChangeResultDTO.applied(snapshot(member), transaction.getId());
    }

    /**
     * 返回{@code spend}。
     *
     * @param operation 操作
     * @return 积分变化结果
     */
    @Override
    @Transactional
    public PointChangeResultDTO spend(PointOperationDTO operation) {
        BotGroupMember member = lockedMember(operation.groupId(), operation.memberId());
        // 行锁后再查流水，等待前一事务提交的重试才能看到已经落库的幂等记录。
        if (existsByIdempotencyKey(operation.idempotencyKey())) {
            return repeated(operation.idempotencyKey(), member);
        }
        if (!member.isEnabled())
            throw new BusinessException(PointErrorCode.ACCOUNT_UNAVAILABLE);
        if (member.getPoints() < operation.amount()) {
            return PointChangeResultDTO.denied(
                PointErrorCode.INSUFFICIENT_POINTS.getMessage().formatted(operation.amount()), snapshot(member));
        }
        member.setPoints(member.getPoints() - operation.amount());
        member.setTotalSpent(Math.addExact(member.getTotalSpent(), operation.amount()));
        botGroupMemberRepository.save(member);
        BotGroupPointTransaction transaction = saveTransaction(operation, member, -operation.amount());
        return PointChangeResultDTO.applied(snapshot(member), transaction.getId());
    }

    /**
     * 返回{@code adjust}。
     *
     * @param groupId 群组标识
     * @param memberId 群成员标识
     * @param targetPoints 目标积分
     * @param idempotencyKey 幂等键
     * @param description 说明
     * @return 积分变化结果
     */
    @Override
    @Transactional
    public PointChangeResultDTO adjust(long groupId, long memberId, long targetPoints, String idempotencyKey,
        String description) {
        if (groupId <= 0 || memberId <= 0) {
            throw new BusinessException(PointErrorCode.ACCOUNT_ID_INVALID);
        }
        if (targetPoints < 0) {
            throw new BusinessException(PointErrorCode.BALANCE_INVALID);
        }
        String normalizedIdempotencyKey = requireText(idempotencyKey);
        BotGroupMember member = lockedMember(groupId, memberId);
        if (existsByIdempotencyKey(normalizedIdempotencyKey)) {
            return repeated(normalizedIdempotencyKey, member);
        }
        long amount = Math.subtractExact(targetPoints, member.getPoints());
        if (amount > 0) {
            member.setTotalEarned(Math.addExact(member.getTotalEarned(), amount));
        } else {
            member.setTotalSpent(Math.addExact(member.getTotalSpent(), Math.abs(amount)));
        }
        member.setPoints(targetPoints);
        botGroupMemberRepository.save(member);

        PointOperationDTO operation = new PointOperationDTO(groupId, member.getId(), null, TransactionType.ADMIN_ADJUST,
            Math.abs(amount), normalizedIdempotencyKey, description);
        BotGroupPointTransaction transaction = saveTransaction(operation, member, amount);
        return PointChangeResultDTO.applied(snapshot(member), transaction.getId());
    }

    /** 每日签到幂等键保证重复请求只产生一条流水。 */
    @Override
    public long countSignInDays(long groupId, long memberId) {
        return botGroupPointTransactionRepository.countByGroupIdAndMemberIdAndTransactionType(groupId,
            canonicalMemberId(groupId, memberId), TransactionType.SIGN_IN.name());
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
     * 按幂等键检查是否存在积分账号。
     *
     * @param idempotencyKey 幂等键
     * @return 检查通过时返回 true
     */
    @Override
    public boolean existsByIdempotencyKey(String idempotencyKey) {
        return CharSequenceUtil.isNotBlank(idempotencyKey)
            && botGroupPointTransactionRepository.existsByIdempotencyKey(idempotencyKey);
    }

    /**
     * 返回{@code locked}成员。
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
     * 保存事务。
     *
     * @param operation 操作
     * @param member 成员
     * @param amount 数量
     * @return 机器人业务群积分事务
     */
    private BotGroupPointTransaction saveTransaction(PointOperationDTO operation, BotGroupMember member, long amount) {
        BotGroupPointTransaction transaction = new BotGroupPointTransaction();
        transaction.setGroupId(operation.groupId());
        transaction.setMemberId(member.getId());
        transaction.setCommandCode(operation.commandCode());
        transaction.setTransactionType(operation.transactionType().name());
        transaction.setAmount(amount);
        transaction.setBalanceAfter(member.getPoints());
        transaction.setIdempotencyKey(operation.idempotencyKey());
        transaction.setDescription(operation.description());
        transaction.setCreatedAt(LocalDateTime.now());
        return botGroupPointTransactionRepository.save(transaction);
    }

    /**
     * 返回快照。
     *
     * @param member 成员
     * @return 积分余额
     */
    private PointBalanceDTO snapshot(BotGroupMember member) {
        return new PointBalanceDTO(member.getPoints(), member.getTotalEarned(), member.getTotalSpent());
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

    /**
     * 返回{@code repeated}。
     *
     * @param idempotencyKey 幂等键
     * @param member 成员
     * @return 积分变化结果
     */
    private PointChangeResultDTO repeated(String idempotencyKey, BotGroupMember member) {
        BotGroupPointTransaction transaction = botGroupPointTransactionRepository.findByIdempotencyKey(idempotencyKey)
            .orElseThrow(() -> new SystemException(PointErrorCode.LEDGER_INCONSISTENT, "幂等流水不存在"));
        if (!member.getGroupId().equals(transaction.getGroupId()) || !member.getId().equals(transaction.getMemberId()))
            throw new SystemException(PointErrorCode.LEDGER_INCONSISTENT, "幂等键属于其他积分账户");
        return PointChangeResultDTO.repeated(snapshot(member), transaction.getId());
    }
}
