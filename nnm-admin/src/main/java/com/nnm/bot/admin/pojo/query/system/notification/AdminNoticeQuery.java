package com.nnm.bot.admin.pojo.query.system.notification;

import com.nnm.bot.admin.constant.AdminNoticeChannel;
import jakarta.validation.constraints.NotNull;

/** 当前管理员查看的收件箱栏目与分页位置。 */
public record AdminNoticeQuery(@NotNull AdminNoticeChannel channel, Integer current, Integer size) {
}
