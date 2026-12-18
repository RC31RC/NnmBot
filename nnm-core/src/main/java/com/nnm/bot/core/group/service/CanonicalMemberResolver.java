package com.nnm.bot.core.group.service;

import com.nnm.bot.common.error.SystemException;
import com.nnm.bot.core.group.constant.BotGroupErrorCode;
import com.nnm.bot.core.group.repository.BotGroupMemberMergeRepository;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Component;

/** 合并后的主键解析只有一个实现；积分写入不使用可能过期的成员缓存。 */
@Component
public class CanonicalMemberResolver {
    public static final int MAX_RESOLUTION_DEPTH = 16;
    @Resource
    private BotGroupMemberMergeRepository botGroupMemberMergeRepository;

    /**
     * 解析规范成员解析器。
     *
     * @param groupId 群组标识
     * @param memberId 群成员标识
     * @return {@code resolve}
     */
    public long resolve(long groupId, long memberId) {
        long current = memberId;
        for (int depth = 0; depth < MAX_RESOLUTION_DEPTH; depth++) {
            long next = botGroupMemberMergeRepository.findByGroupIdAndSourceMemberId(groupId, current)
                .map(alias -> alias.getTargetMemberId()).orElse(current);
            if (next == current)
                return current;
            current = next;
        }
        throw new SystemException(BotGroupErrorCode.MEMBER_MERGE_INCONSISTENT, "成员合并别名超过最大解析深度: " + memberId);
    }
}
