package com.nnm.bot.admin.pojo.dto.bot.command;

/** 可在逻辑群组中选用的命令图片主题。 */
public record BotTemplateThemeDTO(long id, String name, String description, boolean defaultTheme, long groupCount) {
}
