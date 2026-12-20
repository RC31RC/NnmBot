package com.nnm.bot.admin.controller.assembler;

import com.nnm.bot.admin.pojo.dto.auth.LoginTokenDTO;
import com.nnm.bot.admin.pojo.dto.auth.UserInfoDTO;
import com.nnm.bot.admin.pojo.vo.auth.LoginTokenVO;
import com.nnm.bot.admin.pojo.vo.auth.UserInfoVO;

/** 在 HTTP 展示边界转换数据，保持服务传输合同独立。 */
public final class AdminAuthViewAssembler {
    /** 此类型通过静态成员使用，无需创建实例。 */
    private AdminAuthViewAssembler() {}

    /**
     * 将当前数据转换为登录令牌VO。
     *
     * @param loginToken 登录令牌
     * @return 匹配或构造出的结果，无法取得时返回 null
     */
    public static LoginTokenVO toLoginTokenVO(LoginTokenDTO loginToken) {
        if (loginToken == null)
            return null;
        return new LoginTokenVO(loginToken.token(), loginToken.expiresInSeconds(), loginToken.sessionId());
    }

    /**
     * 将当前数据转换为用户信息VO。
     *
     * @param userInfo 用户信息
     * @return 匹配或构造出的结果，无法取得时返回 null
     */
    public static UserInfoVO toUserInfoVO(UserInfoDTO userInfo) {
        if (userInfo == null)
            return null;
        return new UserInfoVO(userInfo.buttons(), userInfo.roles(), userInfo.userId(), userInfo.userName(),
            userInfo.email(), userInfo.avatar());
    }

}
