package com.nnm.bot.admin.pojo.dto.bot.command;

import java.util.UUID;

/** 已发布模板素材的标识和相对 URI，大小以字节计。 */
public record BotTemplateAssetDTO(UUID id, String uri, long size) {
}
