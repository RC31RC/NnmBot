package com.nnm.bot.admin.pojo.dto.bot.group;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

/** 修改逻辑群组的请求。 */
public record BotGroupUpdateDTO(
    /** 群组名称。 */
    @NotBlank String name,
    /** 群组说明。 */
    String description,
    /** 是否启用。 */
    @NotNull Boolean enabled,
    /** 真实 QQ 群号，供 OneBot 识别。 */
    String oneBotGroupId,
    /** 群聊命令图片选用的主题。 */
    @Positive long templateThemeId,
    /** 群组启停涉及跨节点迁移时的确认标识。 */
    String confirmationToken) {
}
