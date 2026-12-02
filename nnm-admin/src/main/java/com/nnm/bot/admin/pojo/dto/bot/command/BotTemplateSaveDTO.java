package com.nnm.bot.admin.pojo.dto.bot.command;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

/** 保存主题内的 HTML 模板。命令及场景须一起分配，空值可保存主题草稿。 */
public record BotTemplateSaveDTO(@Positive long themeId,
    @NotBlank @Pattern(regexp = "[A-Za-z0-9][A-Za-z0-9_-]{0,79}") String templateCode,
    @NotBlank @Size(max = 100) String name, @Positive Long commandId, @Size(max = 48) String scene,
    @NotBlank String htmlContent, boolean enabled) {
}
