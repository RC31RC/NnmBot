package com.nnm.bot.admin.pojo.dto.system;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Size;

/** 当前用户可修改的个人资料和图片 Data URL，不包含登录身份或权限。 */
public record UserProfileDTO(@Size(max = 100) String nickName, @Size(max = 120) @Email String email,
    @Size(max = 30) String phone, @Size(max = 20) String gender, @Size(max = 6_000_000) String avatar,
    @Size(max = 12_000_000) String cardBackground) {
}
