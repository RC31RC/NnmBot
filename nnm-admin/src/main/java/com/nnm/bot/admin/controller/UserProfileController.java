package com.nnm.bot.admin.controller;

import cn.dev33.satoken.annotation.SaCheckLogin;
import cn.dev33.satoken.stp.StpUtil;
import com.nnm.bot.admin.pojo.dto.system.UserPasswordDTO;
import com.nnm.bot.admin.pojo.dto.system.UserProfileDTO;
import com.nnm.bot.admin.pojo.dto.system.UserProfileSnapshotDTO;
import com.nnm.bot.admin.pojo.vo.system.UserProfileVO;
import com.nnm.bot.admin.service.system.UserProfileService;
import com.nnm.bot.common.response.ApiResponse;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** 本人资料接口。只使用登录上下文确定目标用户。 */
@RestController
@RequestMapping("/api/admin/me")
@SaCheckLogin
public class UserProfileController {

    @Resource
    private UserProfileService userProfileService;

    /** @return 当前登录用户的个人资料。 */
    @PostMapping("/profile/query")
    public ApiResponse<UserProfileVO> profile() {
        return ApiResponse.ok(toView(userProfileService.profile(StpUtil.getLoginIdAsLong())));
    }

    /** @param request 本人可编辑的资料；@return 保存后的资料。 */
    @PostMapping("/profile/update")
    public ApiResponse<UserProfileVO> updateProfile(@Valid @RequestBody UserProfileDTO request) {
        return ApiResponse.ok(toView(userProfileService.updateProfile(StpUtil.getLoginIdAsLong(), request)));
    }

    /** @param request 密码变更请求；@return 提交成功后注销该账号的登录会话。 */
    @PostMapping("/password/update")
    public ApiResponse<Void> updatePassword(@Valid @RequestBody UserPasswordDTO request) {
        long userId = StpUtil.getLoginIdAsLong();
        userProfileService.updatePassword(userId, request);
        StpUtil.getStpLogic().logout(userId);
        return ApiResponse.ok();
    }

    /**
     * 将当前数据转换为展示视图。
     *
     * @param userProfileSnapshot 用户个人资料快照
     * @return 用户个人资料
     */
    private UserProfileVO toView(UserProfileSnapshotDTO userProfileSnapshot) {
        UserProfileDTO userProfile = userProfileSnapshot.profile();
        return new UserProfileVO(userProfileSnapshot.username(), userProfile.avatar(), userProfile.cardBackground(),
            userProfile.nickName(), userProfile.email(), userProfile.phone(), userProfile.gender(),
            userProfileSnapshot.qqNumber());
    }
}
