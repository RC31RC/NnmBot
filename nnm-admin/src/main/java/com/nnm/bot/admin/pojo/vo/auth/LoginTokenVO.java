package com.nnm.bot.admin.pojo.vo.auth;

/** 登录返回访问令牌和同一浏览器登录周期内稳定的会话标识，不含刷新凭据。 */
public record LoginTokenVO(String token, long expiresInSeconds, String sessionId) {
}
