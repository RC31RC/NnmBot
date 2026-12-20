package com.nnm.bot.admin.pojo.dto.auth;

/** 请求头指定的浏览器会话与仅由浏览器发送的刷新 Cookie，二者必须匹配。 */
public record RefreshTokenDTO(String sessionId, String refreshToken) {
}
