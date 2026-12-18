package com.nnm.bot.admin.pojo.vo.bot.command;

import java.util.UUID;

/** 主题素材库展示的图片标识、可复制 URI 和字节数。 */
public record BotTemplateAssetVO(UUID id, String uri, long size) {
}
