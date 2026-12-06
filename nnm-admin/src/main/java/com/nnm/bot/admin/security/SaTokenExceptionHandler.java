package com.nnm.bot.admin.security;

import cn.dev33.satoken.exception.NotLoginException;
import cn.dev33.satoken.exception.NotPermissionException;
import cn.dev33.satoken.exception.NotRoleException;
import com.nnm.bot.common.constant.CommonErrorCode;
import com.nnm.bot.common.response.ApiResponse;
import org.springframework.http.ResponseEntity;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/** 将 Sa-Token 认证和权限异常转换为统一管理 API 响应。 */
@RestControllerAdvice
@Order(Ordered.HIGHEST_PRECEDENCE)
public class SaTokenExceptionHandler {

    /**
     * 处理不登录。
     *
     * @param ignored 触发本次处理的异常或失败原因
     * @return 本次操作的响应状态
     */
    @ExceptionHandler(NotLoginException.class)
    public ResponseEntity<ApiResponse<Void>> handleNotLogin(NotLoginException ignored) {
        return ResponseEntity.status(CommonErrorCode.AUTHENTICATION_REQUIRED.getStatus())
            .body(ApiResponse.error(CommonErrorCode.AUTHENTICATION_REQUIRED));
    }

    /**
     * 处理{@code Forbidden}。
     *
     * @param ignored 触发本次处理的异常或失败原因
     * @return 本次操作的响应状态
     */
    @ExceptionHandler({NotPermissionException.class, NotRoleException.class})
    public ResponseEntity<ApiResponse<Void>> handleForbidden(RuntimeException ignored) {
        return ResponseEntity.status(CommonErrorCode.PERMISSION_DENIED.getStatus())
            .body(ApiResponse.error(CommonErrorCode.PERMISSION_DENIED));
    }
}
