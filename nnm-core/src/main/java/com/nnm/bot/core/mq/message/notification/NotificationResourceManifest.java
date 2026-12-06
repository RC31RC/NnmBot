package com.nnm.bot.core.mq.message.notification;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

/** 提交时复制为任务专属对象，后续删除草稿不会破坏在途任务。 */
public record NotificationResourceManifest(UUID submissionId, Map<UUID, NotificationResource> resources,
    Instant expiresAt) {
    /**
     * 初始化通知资源清单持有的状态与依赖。
     *
     * @param submissionId 提交标识
     * @param resources 资源集合
     * @param expiresAt 本次操作使用的截止时间
     */
    public NotificationResourceManifest {
        resources = Map.copyOf(resources);
    }
}
