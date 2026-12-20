package com.nnm.bot.admin.service.system.impl;

import cn.hutool.core.text.CharSequenceUtil;
import com.nnm.bot.admin.constant.AdminAuthErrorCode;
import com.nnm.bot.admin.pojo.dto.system.UserPasswordDTO;
import com.nnm.bot.admin.pojo.dto.system.UserProfileDTO;
import com.nnm.bot.admin.pojo.dto.system.UserProfileSnapshotDTO;
import com.nnm.bot.admin.pojo.entity.system.SysUser;
import com.nnm.bot.admin.repository.system.SysUserRepository;
import com.nnm.bot.admin.service.auth.AuthService;
import com.nnm.bot.admin.service.system.UserProfileService;
import com.nnm.bot.common.error.BusinessException;
import com.nnm.bot.common.transaction.AfterCommitExecutor;
import com.nnm.bot.common.validation.BusinessAssert;
import jakarta.annotation.Resource;
import java.nio.charset.StandardCharsets;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 校验并保存本人资料，QQ 号由用户管理维护。 */
@Service
public class UserProfileServiceImpl implements UserProfileService {

    private static final int PASSWORD_MAX_BYTES = 72;

    @Resource
    private SysUserRepository sysUserRepository;
    @Resource
    private PasswordEncoder passwordEncoder;
    /** 改密提交后注销账号的所有会话。 */
    @Resource
    private AuthService authService;
    /** 回滚时保留原登录。 */
    @Resource
    private AfterCommitExecutor afterCommitExecutor;

    /**
     * 返回个人资料。
     *
     * @param userId 后台用户标识
     * @return 用户个人资料快照
     */
    @Override
    public UserProfileSnapshotDTO profile(long userId) {
        return snapshot(sysUserRepository.findById(userId).filter(SysUser::isEnabled)
            .orElseThrow(() -> new BusinessException(AdminAuthErrorCode.ACCOUNT_UNAVAILABLE)));
    }

    /**
     * 更新个人资料。
     *
     * @param userId 后台用户标识
     * @param userProfile 用户个人资料
     * @return 用户个人资料快照
     */
    @Override
    @Transactional
    public UserProfileSnapshotDTO updateProfile(long userId, UserProfileDTO userProfile) {
        SysUser user = lockedUser(userId);
        user.setNickname(CharSequenceUtil.trimToNull(userProfile.nickName()));
        user.setEmail(CharSequenceUtil.trimToNull(userProfile.email()));
        user.setPhone(CharSequenceUtil.trimToNull(userProfile.phone()));
        user.setGender(CharSequenceUtil.trimToNull(userProfile.gender()));
        user.setAvatar(UserProfileMediaValidator.avatar(userProfile.avatar()));
        user.setCardBackground(UserProfileMediaValidator.cardBackground(userProfile.cardBackground()));
        return snapshot(user);
    }

    /**
     * 更新密码。
     *
     * @param userId 后台用户标识
     * @param userPassword 用户密码
     */
    @Override
    @Transactional
    public void updatePassword(long userId, UserPasswordDTO userPassword) {
        SysUser user = lockedUser(userId);
        BusinessAssert.isTrue(
            userPassword.currentPassword().getBytes(StandardCharsets.UTF_8).length <= PASSWORD_MAX_BYTES
                && passwordEncoder.matches(userPassword.currentPassword(), user.getPassword()),
            AdminAuthErrorCode.CURRENT_PASSWORD_INVALID);
        BusinessAssert.isTrue(userPassword.newPassword().getBytes(StandardCharsets.UTF_8).length <= PASSWORD_MAX_BYTES,
            AdminAuthErrorCode.PASSWORD_TOO_LONG);
        user.setPassword(passwordEncoder.encode(userPassword.newPassword()));
        afterCommitExecutor.execute(() -> authService.revokeAll(userId));
    }

    /**
     * 返回{@code locked}用户。
     *
     * @param userId 后台用户标识
     * @return 后台用户
     */
    private SysUser lockedUser(long userId) {
        return sysUserRepository.lockById(userId).filter(SysUser::isEnabled)
            .orElseThrow(() -> new BusinessException(AdminAuthErrorCode.ACCOUNT_UNAVAILABLE));
    }

    /**
     * 返回快照。
     *
     * @param user 用户
     * @return 用户个人资料快照
     */
    private UserProfileSnapshotDTO snapshot(SysUser user) {
        UserProfileDTO profile = new UserProfileDTO(user.getNickname(), user.getEmail(), user.getPhone(),
            user.getGender(), user.getAvatar(), user.getCardBackground());
        return new UserProfileSnapshotDTO(user.getUsername(), profile, user.getQqNumber());
    }
}
