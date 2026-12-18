package com.nnm.bot.admin.pojo.dto.bot.command;

/** 从独立模板素材存储读取的有界位图。 */
public record BotTemplateAssetImageDTO(String contentType, byte[] bytes) {
}
