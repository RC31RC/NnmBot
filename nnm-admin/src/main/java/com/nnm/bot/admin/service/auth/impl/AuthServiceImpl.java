package com.nnm.bot.admin.service.auth.impl;

import cn.dev33.satoken.SaManager;
import cn.dev33.satoken.session.SaTerminalInfo;
import cn.dev33.satoken.stp.StpLogic;
import cn.dev33.satoken.stp.StpUtil;
import cn.dev33.satoken.stp.parameter.SaLoginParameter;
import cn.hutool.core.text.CharSequenceUtil;
import cn.hutool.core.util.ObjUtil;
import com.nnm.bot.admin.config.properties.AdminSessionProperties;
import com.nnm.bot.admin.constant.AdminAuthErrorCode;
import com.nnm.bot.admin.constant.rbac.RbacErrorCode;
import com.nnm.bot.admin.pojo.dto.auth.LoginDTO;
import com.nnm.bot.admin.pojo.dto.auth.LoginTokenDTO;
import com.nnm.bot.admin.pojo.dto.auth.RefreshTokenDTO;
import com.nnm.bot.admin.pojo.dto.auth.UserInfoDTO;
import com.nnm.bot.admin.pojo.entity.system.SysUser;
import com.nnm.bot.admin.repository.system.SysUserRepository;
import com.nnm.bot.admin.service.auth.AuthService;
import com.nnm.bot.common.error.BusinessException;
import com.nnm.bot.common.validation.BusinessAssert;
import jakarta.annotation.Resource;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 校验后台账号凭据并维护 Sa-Token 登录会话。 */
@Service
public class AuthServiceImpl implements AuthService {

    /** 读取后台账号状态、登录凭据与有效权限。 */
    @Resource
    private SysUserRepository sysUserRepository;
    /** 校验登录输入与数据库里的 BCrypt 密码摘要。 */
    @Resource
    private PasswordEncoder passwordEncoder;

    /** 与默认登录域隔离。刷新凭据只用于换票，管理接口的 StpUtil 不接受该凭据。 */
    private final StpLogic refreshLogic = new StpLogic("admin-refresh");
    /** 普通登录与记住我的最长有效期。 */
    @Resource
    private AdminSessionProperties adminSessionProperties;

    /** 校验账号后创建独立设备会话，所有设备沿用 Sa-Token 的并发数限制。 */
    @Override
    @Transactional
    public LoginTokenDTO login(LoginDTO loginDTO) {
        SysUser user = sysUserRepository.lockByUsername(CharSequenceUtil.trim(loginDTO.userName()))
            .orElseThrow(() -> new BusinessException(AdminAuthErrorCode.INVALID_CREDENTIALS));
        BusinessAssert.isTrue(passwordEncoder.matches(loginDTO.password(), user.getPassword()),
            AdminAuthErrorCode.INVALID_CREDENTIALS);
        BusinessAssert.isTrue(user.isEnabled(), AdminAuthErrorCode.ACCOUNT_UNAVAILABLE);
        long lifetime = (loginDTO.rememberMe() ? adminSessionProperties.rememberLifetime()
            : adminSessionProperties.refreshLifetime()).toSeconds();
        return issue(user.getId(), UUID.randomUUID().toString(), lifetime);
    }

    /** 先定位账号，再在账号锁内复核刷新凭据。并发请求只有第一个能消费同一张票。 */
    @Override
    @Transactional
    public LoginTokenDTO refresh(RefreshTokenDTO refreshTokenDTO) {
        long userId = lockSession(refreshTokenDTO);
        long remaining = refreshLogic.getTokenTimeout(refreshTokenDTO.refreshToken());
        BusinessAssert.isTrue(remaining > 0, AdminAuthErrorCode.TOKEN_INVALID);
        revokeDevice(userId, refreshTokenDTO.sessionId());
        return issue(userId, refreshTokenDTO.sessionId(), remaining);
    }

    /** 已失效的访问令牌不妨碍注销该设备。 */
    @Override
    @Transactional
    public void logout(RefreshTokenDTO refreshTokenDTO) {
        long userId = lockSession(refreshTokenDTO);
        revokeDevice(userId, refreshTokenDTO.sessionId());
    }

    /** 验证 Cookie 与页面的会话标识，防止旧标签页在切换账号后沿用新登录。 */
    private long lockSession(RefreshTokenDTO credentials) {
        String token = credentials.refreshToken();
        BusinessAssert.isTrue(CharSequenceUtil.isNotBlank(token), AdminAuthErrorCode.TOKEN_INVALID);
        Object loginId = refreshLogic.getLoginIdByToken(token);
        BusinessAssert.isTrue(loginId != null, AdminAuthErrorCode.TOKEN_INVALID);
        long userId = parseLoginId(loginId);
        sysUserRepository.lockById(userId).filter(SysUser::isEnabled)
            .orElseThrow(() -> new BusinessException(AdminAuthErrorCode.ACCOUNT_UNAVAILABLE));
        SaTerminalInfo terminal = refreshLogic.getTerminalInfoByToken(token);
        BusinessAssert.isTrue(terminal != null && CharSequenceUtil.isNotBlank(credentials.sessionId())
            && credentials.sessionId().equals(terminal.getDeviceId()), AdminAuthErrorCode.TOKEN_INVALID);
        return userId;
    }

    /** 两个登录域以同一随机设备 ID 配对。访问令牌不能超过本次登录的剩余期限。 */
    private LoginTokenDTO issue(long userId, String sessionId, long lifetime) {
        long timeout = SaManager.getConfig().getTimeout();
        long accessSeconds = timeout > 0 ? Math.min(timeout, lifetime) : lifetime;
        String refreshToken =
            refreshLogic.createLoginSession(userId, new SaLoginParameter().setDeviceId(sessionId).setTimeout(lifetime));
        try {
            String token = StpUtil.createLoginSession(userId,
                new SaLoginParameter().setDeviceId(sessionId).setTimeout(accessSeconds));
            return new LoginTokenDTO(token, accessSeconds, sessionId, refreshToken, lifetime);
        } catch (RuntimeException failure) {
            refreshLogic.logoutByTokenValue(refreshToken);
            throw failure;
        }
    }

    /** 管理员踢出设备时一并撤销刷新会话，其他设备继续在线。 */
    @Override
    @Transactional
    public long kickout(String token) {
        Object loginId = StpUtil.getLoginIdByToken(token);
        BusinessAssert.isTrue(loginId != null, RbacErrorCode.ONLINE_SESSION_NOT_FOUND);
        long userId = parseLoginId(loginId);
        sysUserRepository.lockById(userId)
            .orElseThrow(() -> new BusinessException(RbacErrorCode.ONLINE_SESSION_NOT_FOUND));
        SaTerminalInfo terminal = StpUtil.getStpLogic().getTerminalInfoByToken(token);
        BusinessAssert.isTrue(terminal != null && CharSequenceUtil.isNotBlank(terminal.getDeviceId()),
            RbacErrorCode.ONLINE_SESSION_NOT_FOUND);
        revokeDevice(userId, terminal.getDeviceId());
        return userId;
    }

    /** 仅删除对应设备的两枚令牌，访问令牌自然过期时可能只剩刷新会话。 */
    private void revokeDevice(long userId, String sessionId) {
        for (StpLogic logic : List.of(refreshLogic, StpUtil.getStpLogic())) {
            // 按设备清理也能移除已过期令牌的终端记录，避免换票时挤占其他设备的登录名额。
            logic.logout(userId, logic.createSaLogoutParameter().setDeviceId(sessionId));
        }
    }

    /** 账号安全变更提交后同时失效两个登录域。 */
    @Override
    public void revokeAll(long userId) {
        refreshLogic.logout(userId);
        StpUtil.logout(userId);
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
