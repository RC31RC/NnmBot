package com.nnm.bot.admin.pojo.vo.bot.command;

import java.util.List;

/** 模板管理页使用的主题资料和 HTML 原文。 */
public record BotTemplateThemeTemplatesVO(BotTemplateThemeVO theme, List<BotTemplateVO> templates) {
}
