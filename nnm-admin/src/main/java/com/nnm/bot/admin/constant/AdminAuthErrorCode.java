package com.nnm.bot.admin.constant;

import com.nnm.bot.common.error.ErrorCode;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;

/** 管理端登录、会话和账号状态相关的稳定错误码。 */
@Getter
@RequiredArgsConstructor
public enum AdminAuthErrorCode implements ErrorCode {
    INVALID_CREDENTIALS(401101, "用户名或密码错误", HttpStatus.UNAUTHORIZED),
    ACCOUNT_UNAVAILABLE(401102, "账号不可用", HttpStatus.UNAUTHORIZED),
    TOKEN_INVALID(401103, "登录令牌无效", HttpStatus.UNAUTHORIZED),
    CURRENT_PASSWORD_INVALID(400121, "当前密码不正确", HttpStatus.BAD_REQUEST),
    PASSWORD_TOO_LONG(400123, "密码不能超过 72 个 UTF-8 字节", HttpStatus.BAD_REQUEST),
    PROFILE_IMAGE_INVALID(400124, "头像或名片背景图片格式无效", HttpStatus.BAD_REQUEST),
    PROFILE_IMAGE_TOO_LARGE(400125, "头像或名片背景图片过大", HttpStatus.BAD_REQUEST),
    QQ_IDENTITY_ALREADY_BOUND(409121, "该 QQ 号已绑定其他系统账号", HttpStatus.CONFLICT);

    private final int code;
    private final String message;
    private final HttpStatus status;
}
