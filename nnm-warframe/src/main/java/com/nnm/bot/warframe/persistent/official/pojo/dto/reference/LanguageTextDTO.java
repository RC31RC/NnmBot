package com.nnm.bot.warframe.persistent.official.pojo.dto.reference;

/** 翻译命令的双语查询投影，不读取审核原文及结构状态。 */
public record LanguageTextDTO(String bkey, String text, String zhText) {
}
