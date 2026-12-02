package com.nnm.bot.admin.service.system.impl;

import cn.hutool.core.text.CharSequenceUtil;
import com.nnm.bot.admin.constant.AdminAuthErrorCode;
import com.nnm.bot.admin.pojo.dto.system.UserPasswordDTO;
import com.nnm.bot.admin.pojo.dto.system.UserProfileDTO;
import com.nnm.bot.admin.pojo.dto.system.UserProfileSnapshotDTO;
import com.nnm.bot.admin.pojo.entity.system.SysUser;
import com.nnm.bot.admin.repository.system.SysUserRepository;
import com.nnm.bot.admin.service.system.UserProfileService;
import com.nnm.bot.common.error.BusinessException;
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
    private SysUserRepository userRepository;
    @Resource
    private PasswordEncoder passwordEncoder;

    @Override
    public UserProfileSnapshotDTO profile(long userId) {
        return snapshot(userRepository.findById(userId).filter(SysUser::isEnabled)
            .orElseThrow(() -> new BusinessException(AdminAuthErrorCode.ACCOUNT_UNAVAILABLE)));
    }

    @Override
    @Transactional
    public UserProfileSnapshotDTO updateProfile(long userId, UserProfileDTO request) {
        SysUser user = lockedUser(userId);
        user.setNickname(CharSequenceUtil.trimToNull(request.nickName()));
        user.setEmail(CharSequenceUtil.trimToNull(request.email()));
        user.setPhone(CharSequenceUtil.trimToNull(request.phone()));
        user.setGender(CharSequenceUtil.trimToNull(request.gender()));
        user.setAvatar(UserProfileMediaValidator.avatar(request.avatar()));
        user.setCardBackground(UserProfileMediaValidator.cardBackground(request.cardBackground()));
        return snapshot(user);
    }

    @Override
    @Transactional
    public void updatePassword(long userId, UserPasswordDTO request) {
        SysUser user = lockedUser(userId);
        BusinessAssert.isTrue(
            request.currentPassword().getBytes(StandardCharsets.UTF_8).length <= PASSWORD_MAX_BYTES
                && passwordEncoder.matches(request.currentPassword(), user.getPassword()),
            AdminAuthErrorCode.CURRENT_PASSWORD_INVALID);
        BusinessAssert.isTrue(request.newPassword().getBytes(StandardCharsets.UTF_8).length <= PASSWORD_MAX_BYTES,
            AdminAuthErrorCode.PASSWORD_TOO_LONG);
        user.setPassword(passwordEncoder.encode(request.newPassword()));
    }

    private SysUser lockedUser(long userId) {
        return userRepository.lockById(userId).filter(SysUser::isEnabled)
            .orElseThrow(() -> new BusinessException(AdminAuthErrorCode.ACCOUNT_UNAVAILABLE));
    }

    private UserProfileSnapshotDTO snapshot(SysUser user) {
        UserProfileDTO profile = new UserProfileDTO(user.getNickname(), user.getEmail(), user.getPhone(),
            user.getGender(), user.getAvatar(), user.getCardBackground());
        return new UserProfileSnapshotDTO(user.getUsername(), profile, user.getQqNumber());
    }
}
