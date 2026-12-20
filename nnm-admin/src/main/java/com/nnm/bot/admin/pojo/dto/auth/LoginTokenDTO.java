package com.nnm.bot.admin.pojo.dto.auth;

/** 登录或轮换结果。刷新令牌只供控制器写入 HttpOnly Cookie，两项剩余期限均以秒计。 */
public record LoginTokenDTO(String token, long expiresInSeconds, String sessionId, String refreshToken,
    long refreshExpiresInSeconds) {
}
