package com.nnm.bot.admin.pojo.dto.bot.scope;

/** 同步群成员时只需账号主键和已绑定的 QQ 号。 */
public record BotScopeAccountDTO(Long id, String qqNumber) {
}
