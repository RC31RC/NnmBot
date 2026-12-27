package com.nnm.bot.admin.pojo.dto.bot.notification;

import com.nnm.bot.core.mq.message.notification.NotificationContent;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import java.time.Instant;

/** 管理端通知快照。全体提醒仅在提交人明确勾选时生效。 */
public record BotGroupNotificationDTO(@NotNull UUID submissionId,
    @NotEmpty @Size(max = 200) List<@NotNull @Positive Long> groupIds, @NotNull NotificationContent content,
    Instant scheduledAt, boolean mentionAll) {
    /**
     * 构造机器人业务群通知DTO并初始化随结果传递的数据。
     *
     * @param submissionId 提交标识
     * @param groupIds 组标识集合
     * @param content 内容
     * @param scheduledAt 本次操作使用的已调度时间
     * @param mentionAll 是否只投递到支持全体提醒的渠道，并在首条消息提醒全体
     */
    public BotGroupNotificationDTO {
        if (groupIds != null)
            groupIds = Collections.unmodifiableList(new ArrayList<>(groupIds));
    }
}
