package com.nnm.bot.admin.pojo.vo.system;

/** 个人中心展示的后台用户资料与已配置的 QQ 号。 */
public record UserProfileVO(String username, String avatar, String cardBackground, String nickName, String email,
    String phone, String gender, String qqNumber) {

}
