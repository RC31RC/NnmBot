package com.nnm.bot.admin.pojo.dto.bot.command;

import jakarta.validation.constraints.Positive;

/** 删除单个模板时可指定接管当前命令场景的模板。 */
public record BotTemplateDeleteDTO(
    @Positive
    Long replacementTemplateId) {
}
