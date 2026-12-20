package com.nnm.bot.admin.pojo.dto.auth;

import jakarta.validation.constraints.NotBlank;

/** 管理端账号凭据与登录期限选择。 */
public record LoginDTO(@NotBlank(message = "用户名不能为空") String userName, @NotBlank(message = "密码不能为空") String password,
    boolean rememberMe) {
}
