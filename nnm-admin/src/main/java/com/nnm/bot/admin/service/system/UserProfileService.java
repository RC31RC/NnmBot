package com.nnm.bot.admin.service.system;

import com.nnm.bot.admin.pojo.dto.system.UserPasswordDTO;
import com.nnm.bot.admin.pojo.dto.system.UserProfileDTO;
import com.nnm.bot.admin.pojo.dto.system.UserProfileSnapshotDTO;
import com.nnm.bot.common.error.BusinessException;

/** 管理已登录用户本人的资料和密码。 */
public interface UserProfileService {

    /**
     * 查询本人资料。
     *
     * @param userId 当前登录用户主键
     * @return 当前资料和已验证的 QQ 号
     * @throws BusinessException 账号不可用时
     */
    UserProfileSnapshotDTO profile(long userId);

    /**
     * 保存本人资料。
     *
     * @param userId 当前登录用户主键
     * @param userProfileDTO 可自助编辑的资料
     * @return 保存后的资料
     * @throws BusinessException 账号不可用时
     */
    UserProfileSnapshotDTO updateProfile(long userId, UserProfileDTO userProfileDTO);

    /**
     * 在当前密码通过后变更密码并使待验证请求失效。
     *
     * @param userId 当前登录用户主键
     * @param userPasswordDTO 当前密码及新密码
     * @throws BusinessException 账号不可用、密码错误或新密码过长时
     */
    void updatePassword(long userId, UserPasswordDTO userPasswordDTO);

}
