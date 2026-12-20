package com.nnm.bot.admin.controller;

import com.nnm.bot.admin.controller.assembler.AdminAuthViewAssembler;
import com.nnm.bot.admin.pojo.dto.auth.LoginDTO;
import com.nnm.bot.admin.pojo.dto.auth.LoginTokenDTO;
import com.nnm.bot.admin.pojo.dto.auth.RefreshTokenDTO;
import com.nnm.bot.admin.pojo.vo.auth.LoginTokenVO;
import com.nnm.bot.admin.service.auth.AuthService;
import com.nnm.bot.common.response.ApiResponse;
import jakarta.annotation.Resource;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseCookie;
import org.springframework.web.bind.annotation.CookieValue;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** 管理端登录协议。刷新凭据仅在认证路径通过 HttpOnly Cookie 收发。 */
@RestController
@RequestMapping("/api/admin/auth")
public class AuthController {
    private static final String REFRESH_COOKIE = "nnm_refresh";
    private static final String SESSION_HEADER = "X-Nnm-Session";
    /** 负责凭据验证和会话轮换。 */
    @Resource
    private AuthService authService;

    /** 登录成功时返回短期访问令牌并写入独立的刷新 Cookie。 */
    @PostMapping(value = "/login", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ApiResponse<LoginTokenVO> login(@Valid @RequestBody LoginDTO loginDTO, HttpServletRequest request,
        HttpServletResponse response) {
        return writeLogin(authService.login(loginDTO), request, response);
    }

    /** 令牌过期时通过 Cookie 和页面所属会话换取新令牌。 */
    @PostMapping("/refresh")
    public ApiResponse<LoginTokenVO> refresh(@RequestHeader(value = SESSION_HEADER, required = false) String sessionId,
        @CookieValue(value = REFRESH_COOKIE, required = false) String refreshToken, HttpServletRequest request,
        HttpServletResponse response) {
        return writeLogin(authService.refresh(new RefreshTokenDTO(sessionId, refreshToken)), request, response);
    }

    /** 仅在匹配当前浏览器会话时删除 Cookie，避免旧标签页清除新登录。 */
    @PostMapping("/logout")
    public ApiResponse<Void> logout(@RequestHeader(value = SESSION_HEADER, required = false) String sessionId,
        @CookieValue(value = REFRESH_COOKIE, required = false) String refreshToken, HttpServletRequest request,
        HttpServletResponse response) {
        authService.logout(new RefreshTokenDTO(sessionId, refreshToken));
        writeCookie(request, response, "", 0);
        return ApiResponse.ok();
    }

    /** 登录与续签共用同一输出边界，JSON 不暴露刷新令牌。 */
    private ApiResponse<LoginTokenVO> writeLogin(LoginTokenDTO loginToken, HttpServletRequest request,
        HttpServletResponse response) {
        writeCookie(request, response, loginToken.refreshToken(), loginToken.refreshExpiresInSeconds());
        return ApiResponse.ok(AdminAuthViewAssembler.toLoginTokenVO(loginToken));
    }

    /** 仅当前主机可用，本地 HTTP 调试和 HTTPS 使用各自的安全传输标志。 */
    private void writeCookie(HttpServletRequest request, HttpServletResponse response, String value, long seconds) {
        ResponseCookie cookie = ResponseCookie.from(REFRESH_COOKIE, value).httpOnly(true).secure(request.isSecure())
            .sameSite("Strict").path("/api/admin/auth").maxAge(seconds).build();
        response.setHeader(HttpHeaders.CACHE_CONTROL, "no-store");
        response.addHeader(HttpHeaders.SET_COOKIE, cookie.toString());
    }
}
