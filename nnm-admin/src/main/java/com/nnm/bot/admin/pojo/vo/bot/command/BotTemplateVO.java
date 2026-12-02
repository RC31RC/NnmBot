package com.nnm.bot.admin.pojo.vo.bot.command;

import java.time.LocalDateTime;

/** 模板内容及主题内的命令场景归属。 */
public record BotTemplateVO(Long id, long themeId, String templateCode, String name, Long commandId, String scene,
    String htmlContent, boolean enabled, LocalDateTime createdAt, LocalDateTime updatedAt) {
}
