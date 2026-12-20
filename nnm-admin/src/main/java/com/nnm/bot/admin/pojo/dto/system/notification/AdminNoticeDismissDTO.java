package com.nnm.bot.admin.pojo.dto.system.notification;

import com.nnm.bot.admin.constant.AdminNoticeChannel;
import jakarta.validation.constraints.NotNull;

/** 仅关闭指定栏目的提醒，不改变任务和审核状态。 */
public record AdminNoticeDismissDTO(@NotNull AdminNoticeChannel channel) {
}
