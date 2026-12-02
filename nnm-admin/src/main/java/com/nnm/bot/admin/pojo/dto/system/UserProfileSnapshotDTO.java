package com.nnm.bot.admin.pojo.dto.system;

/** 当前用户的资料及已经验证的 QQ 身份。 */
public record UserProfileSnapshotDTO(String username, UserProfileDTO profile, String qqNumber) {
}
