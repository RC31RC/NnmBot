package com.nnm.bot.admin.pojo.dto.bot.command;

import java.util.List;

/** 主题资料与归属该主题的全部模板。 */
public record BotTemplateThemeTemplatesDTO(BotTemplateThemeDTO theme, List<BotTemplateDTO> templates) {
}
