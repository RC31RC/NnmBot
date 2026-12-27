package com.nnm.bot.core.plugin.api;

/** 同一主题内的模板查询键，由插件命令编码和回复场景确定。 */
public record CommandTemplateKeyDTO(String commandCode, String scene) {
}
