package com.nnm.bot.admin.pojo.dto.bot.group;

import jakarta.validation.constraints.NotNull;

/** 修改群组成员基础配置的请求，不包含积分余额。 */
public record BotGroupMemberUpdateDTO(
    /** 是否启用成员。 */
    @NotNull Boolean enabled) {
}
