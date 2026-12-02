package com.nnm.bot.admin.pojo.dto.system;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** 当前用户修改密码所需的凭据。 */
public record UserPasswordDTO(@NotBlank @Size(max = 100) String currentPassword,
    @NotBlank @Size(min = 6, max = 100) String newPassword) {
}
