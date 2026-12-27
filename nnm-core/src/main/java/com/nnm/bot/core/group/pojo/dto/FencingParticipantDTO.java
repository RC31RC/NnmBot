package com.nnm.bot.core.group.pojo.dto;

/** 本条回复涉及的已启用群成员，发送渠道确定后只使用对应平台身份。 */
public record FencingParticipantDTO(long playerId, String qqId, String memberOpenid) {
}
