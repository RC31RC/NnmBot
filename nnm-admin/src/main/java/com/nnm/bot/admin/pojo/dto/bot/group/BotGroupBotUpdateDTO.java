package com.nnm.bot.admin.pojo.dto.bot.group;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

public record BotGroupBotUpdateDTO(@NotNull Boolean enabled, @Min(0) @Max(10000) int replyPriority,
    String confirmationToken) {
    /**
     * 构造机器人业务群机器人更新DTO并初始化随结果传递的数据。
     *
     * @param enabled 启用
     * @param replyPriority 回复优先级
     */
    public BotGroupBotUpdateDTO(Boolean enabled, int replyPriority) {
        this(enabled, replyPriority, null);
    }
}
