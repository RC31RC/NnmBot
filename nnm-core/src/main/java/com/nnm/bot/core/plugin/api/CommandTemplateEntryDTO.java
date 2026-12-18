package com.nnm.bot.core.plugin.api;

/** 已启用的场景模板，主题相同的群共享一份正文。 */
public record CommandTemplateEntryDTO(long themeId, String commandCode, String scene, String code, String html) {
}
