package com.nnm.bot.admin.pojo.dto.bot.command;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

/** 删除主题时指定接收现有群组的另一主题。 */
public record BotTemplateThemeDeleteDTO(
    @NotNull
    @Positive
    Long replacementThemeId) {
}
