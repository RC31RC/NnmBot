package com.nnm.bot.admin.pojo.dto.bot.command;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** 创建或修改主题名称和用途说明。 */
public record BotTemplateThemeSaveDTO(@NotBlank @Size(max = 100) String name, @Size(max = 255) String description) {
}
