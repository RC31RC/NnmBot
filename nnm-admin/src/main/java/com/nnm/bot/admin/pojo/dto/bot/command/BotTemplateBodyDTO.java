package com.nnm.bot.admin.pojo.dto.bot.command;

/** 一个主题内的启用场景与正文投影，不装载完整管理实体。 */
public record BotTemplateBodyDTO(String commandCode, String scene, String code, String html) {
}
