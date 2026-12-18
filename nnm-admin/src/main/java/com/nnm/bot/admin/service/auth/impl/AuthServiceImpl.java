package com.nnm.bot.admin.service.auth.impl;

import cn.hutool.core.text.CharSequenceUtil;

import com.nnm.bot.admin.constant.AdminAuthErrorCode;
import com.nnm.bot.admin.pojo.dto.auth.LoginDTO;
import cn.hutool.core.util.ObjUtil;

import cn.dev33.satoken.SaManager;
import cn.dev33.satoken.dao.SaTokenDao;
import cn.dev33.satoken.stp.StpUtil;
import com.nnm.bot.admin.pojo.entity.system.SysUser;
import com.nnm.bot.admin.pojo.dto.auth.LoginTokenDTO;
import com.nnm.bot.admin.pojo.dto.auth.RefreshTokenDTO;
import com.nnm.bot.admin.pojo.dto.auth.UserInfoDTO;
import com.nnm.bot.admin.repository.system.SysUserRepository;
import com.nnm.bot.admin.service.auth.AuthService;
import com.nnm.bot.common.error.BusinessException;
import jakarta.annotation.Resource;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.util.Comparator;
import java.util.List;

/** 校验后台账号凭据并维护 Sa-Token 登录会话。 */
@Service
public class AuthServiceImpl implements AuthService {

    /** 读取后台账号状态、登录凭据与有效权限。 */
    @Resource
    private SysUserRepository sysUserRepository;
    /** 校验登录输入与数据库里的 BCrypt 密码摘要。 */
    @Resource
    private PasswordEncoder passwordEncoder;

    /**
     * 返回登录。
     *
     * @param loginDTO 业务输入中的登录
     * @return 登录令牌
     */
    @Override
    public LoginTokenDTO login(LoginDTO loginDTO) {
        SysUser user = sysUserRepository.findByUsernameIgnoreCase(CharSequenceUtil.trim(loginDTO.userName()))
            .orElseThrow(() -> new BusinessException(AdminAuthErrorCode.INVALID_CREDENTIALS));
        if (!passwordEncoder.matches(loginDTO.password(), user.getPassword())) {
            throw new BusinessException(AdminAuthErrorCode.INVALID_CREDENTIALS);
        }
        if (!user.isEnabled()) {
            throw new BusinessException(AdminAuthErrorCode.ACCOUNT_UNAVAILABLE);
        }

        return login(user.getId());
    }

    /**
     * 返回刷新。
     *
     * @param refreshToken 刷新令牌
     * @return 登录令牌
     */
    @Override
    public LoginTokenDTO refresh(RefreshTokenDTO refreshToken) {
        String token = CharSequenceUtil.trim(refreshToken.token());
        Object loginId = CharSequenceUtil.isBlank(token) ? null : StpUtil.getLoginIdByToken(token);
        if (loginId == null || CharSequenceUtil.isBlank(String.valueOf(loginId))) {
            throw new BusinessException(AdminAuthErrorCode.TOKEN_INVALID);
        }
        long userId = parseLoginId(loginId);
        sysUserRepository.findById(userId).filter(SysUser::isEnabled)
            .orElseThrow(() -> new BusinessException(AdminAuthErrorCode.ACCOUNT_UNAVAILABLE));

        StpUtil.renewTimeout(token, SaManager.getConfig().getTimeout());
        return tokenView(token);
    }

    /** 处理退出登录相关状态。 */
    @Override
    public void logout() {
        StpUtil.logout();
    }

    /**
     * 返回当前用户。
     *
     * @param userId 后台用户标识
     * @return 用户信息
     */
    @Override
    public UserInfoDTO currentUser(long userId) {
        SysUser user = sysUserRepository.findWithAuthoritiesById(userId).filter(SysUser::isEnabled)
            .orElseThrow(() -> new BusinessException(AdminAuthErrorCode.ACCOUNT_UNAVAILABLE));

        List<String> roles =
            user.getRoles().stream().filter(role -> role.isEnabled()).map(role -> role.getCode()).sorted().toList();

        List<String> buttons = user.getRoles().stream().filter(role -> role.isEnabled())
            .flatMap(role -> role.getPermissions().stream()).filter(permission -> permission.isEnabled())
            .map(permission -> permission.getCode()).distinct().sorted(Comparator.naturalOrder()).toList();

        return new UserInfoDTO(buttons, roles, user.getId(),
            ObjUtil.defaultIfNull(user.getNickname(), user.getUsername()),
            CharSequenceUtil.emptyIfNull(user.getEmail()), user.getAvatar());
    }

    /**
     * 返回登录。
     *
     * @param userId 后台用户标识
     * @return 登录令牌
     */
    private LoginTokenDTO login(long userId) {
        StpUtil.login(userId);
        return tokenView(StpUtil.getTokenValue());
    }

    /**
     * 返回令牌展示对象。
     *
     * @param token 令牌
     * @return 登录令牌
     */
    private LoginTokenDTO tokenView(String token) {
        long remaining = StpUtil.getStpLogic().getTokenTimeout(token);
        if (remaining == SaTokenDao.NOT_VALUE_EXPIRE) {
            throw new BusinessException(AdminAuthErrorCode.TOKEN_INVALID);
        }
        return new LoginTokenDTO(token, remaining);
    }

    /**
     * 解析登录标识。
     *
     * @param loginId 登录标识
     * @return 解析登录标识
     */
    private long parseLoginId(Object loginId) {
        try {
            return Long.parseLong(String.valueOf(loginId));
        } catch (NumberFormatException e) {
            throw new BusinessException(AdminAuthErrorCode.TOKEN_INVALID);
        }
    }

}
