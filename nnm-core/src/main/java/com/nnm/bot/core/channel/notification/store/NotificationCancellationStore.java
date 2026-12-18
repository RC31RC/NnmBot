package com.nnm.bot.core.channel.notification.store;

import io.github.rdt.state.SharedStateStore;
import jakarta.annotation.Resource;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import org.springframework.stereotype.Component;

/** 调度节点与 owner 节点显式共享取消身份；读取失败不允许继续产生平台副作用。 */
@Component
public class NotificationCancellationStore {
    @Resource
    private SharedStateStore sharedStateStore;

    /**
     * 处理取消相关状态。
     *
     * @param submissionId 提交标识
     * @param expiresAt 本次操作使用的截止时间
     */
    public void cancel(UUID submissionId, Instant expiresAt) {
        Duration ttl = Duration.between(Instant.now(), expiresAt).plusMinutes(1);
        sharedStateStore.put("notification-cancel:" + submissionId, true,
            ttl.isNegative() || ttl.isZero() ? Duration.ofMinutes(1) : ttl);
    }

    /**
     * 检查已取消是否满足条件。
     *
     * @param submissionId 提交标识
     * @return 检查通过时返回 true
     */
    public boolean cancelled(UUID submissionId) {
        return sharedStateStore.<Boolean>get("notification-cancel:" + submissionId, Boolean.class).orElse(false);
    }
}
