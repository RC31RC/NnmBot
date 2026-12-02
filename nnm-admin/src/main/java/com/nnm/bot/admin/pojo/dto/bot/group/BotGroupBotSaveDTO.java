package com.nnm.bot.admin.pojo.dto.bot.group;

import jakarta.validation.constraints.NotNull;

/** 给指定逻辑群组授权一个机器人实例，群聊标识由群组提供。 */
public record BotGroupBotSaveDTO(
    /** 机器人实例主键。 */
    @NotNull Long botInstanceId,
    /** 是否启用绑定。 */
    @NotNull Boolean enabled,
    /** 对当前跨节点迁移方案的确认标识。 */
    String confirmationToken) {
}
