package com.nnm.bot.admin.service.auth;

import com.nnm.bot.admin.pojo.dto.auth.LoginDTO;
import com.nnm.bot.admin.pojo.dto.auth.LoginTokenDTO;
import com.nnm.bot.admin.pojo.dto.auth.RefreshTokenDTO;
import com.nnm.bot.admin.pojo.dto.auth.UserInfoDTO;

/** 管理端登录、会话续期及当前用户信息查询。 */
public interface AuthService {

    /**
     * 校验凭据并创建登录会话。
     *
     * @param loginDTO 登录凭据
     * @return 新建会话的令牌信息
     */
    LoginTokenDTO login(LoginDTO loginDTO);

    /** 验证独立的刷新会话并轮换两枚令牌，过期或已消费的刷新令牌不可重用。 */
    LoginTokenDTO refresh(RefreshTokenDTO refreshTokenDTO);

    /** 即使访问令牌过期，仍可用刷新凭据注销当前设备。 */
    void logout(RefreshTokenDTO refreshTokenDTO);

    /** 密码变更或账号停用后注销全部设备。 */
    void revokeAll(long userId);

    /** 管理员强制下线指定访问令牌及其对应的刷新会话，返回所属账号。 */
    long kickout(String token);

    /**
     * 查询指定用户的管理端资料及权限视图。
     *
     * @param userId 用户主键
     * @return 当前用户信息
     */
    UserInfoDTO currentUser(long userId);
}
