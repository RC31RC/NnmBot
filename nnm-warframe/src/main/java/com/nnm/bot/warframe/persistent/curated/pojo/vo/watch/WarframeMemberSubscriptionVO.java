package com.nnm.bot.warframe.persistent.curated.pojo.vo.watch;

import java.time.LocalDateTime;

/** 展示成员持久化的订阅规则和开关。 */
public record WarframeMemberSubscriptionVO(Long id, String watchType, String watchKey, String watchValue,
    boolean enabled, boolean notifyEnabled, LocalDateTime createdAt, LocalDateTime updatedAt) {
}
