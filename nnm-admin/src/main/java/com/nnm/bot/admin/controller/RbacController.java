package com.nnm.bot.admin.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import cn.dev33.satoken.stp.StpUtil;
import cn.hutool.core.text.CharSequenceUtil;
import cn.hutool.core.util.ObjUtil;
import com.nnm.bot.admin.controller.assembler.AdminAuthViewAssembler;
import com.nnm.bot.admin.controller.assembler.AdminSystemViewAssembler;
import com.nnm.bot.admin.pojo.query.system.RoleQuery;
import com.nnm.bot.admin.pojo.query.system.UserQuery;
import com.nnm.bot.admin.pojo.vo.auth.UserInfoVO;
import com.nnm.bot.admin.pojo.vo.system.MenuVO;
import com.nnm.bot.admin.pojo.vo.system.PermissionVO;
import com.nnm.bot.admin.pojo.vo.system.RoleListVO;
import com.nnm.bot.admin.pojo.vo.system.UserListVO;
import com.nnm.bot.admin.service.auth.AuthService;
import com.nnm.bot.admin.service.system.RbacQueryService;
import com.nnm.bot.common.response.ApiResponse;
import com.nnm.bot.common.response.PageResult;
import com.nnm.bot.common.web.EmptyDTO;
import jakarta.annotation.Resource;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import java.util.List;

/** 提供当前用户可见的菜单、权限和会话视图。 */
@RestController
@RequestMapping("/api/admin")
public class RbacController {

    @Resource
    private AuthService authService;
    @Resource
    private RbacQueryService rbacQueryService;

    @PostMapping("/me")
    public ApiResponse<UserInfoVO> me(@RequestBody(required = false) EmptyDTO ignored) {
        return ApiResponse.ok(AdminAuthViewAssembler.toUserInfoVO(authService.currentUser(StpUtil.getLoginIdAsLong())));
    }

    @PostMapping("/users/query")
    @SaCheckPermission("system:user:view")
    public ApiResponse<PageResult<UserListVO>> users(@RequestBody UserQuery request) {
        return ApiResponse.ok(
            AdminSystemViewAssembler.toUserListVO(rbacQueryService.users(StpUtil.getLoginIdAsLong(), request.userName(),
                ObjUtil.defaultIfNull(request.current(), 1), ObjUtil.defaultIfNull(request.size(), 20))));
    }

    @PostMapping("/roles/query")
    @SaCheckPermission("system:role:view")
    public ApiResponse<PageResult<RoleListVO>> roles(@RequestBody RoleQuery request) {
        String keyword = CharSequenceUtil.isBlank(request.roleName()) ? request.roleCode() : request.roleName();
        return ApiResponse.ok(AdminSystemViewAssembler.toRoleListVO(rbacQueryService.roles(StpUtil.getLoginIdAsLong(),
            keyword, ObjUtil.defaultIfNull(request.current(), 1), ObjUtil.defaultIfNull(request.size(), 20))));
    }

    @PostMapping("/permissions/query")
    @SaCheckPermission("system:role:assign")
    public ApiResponse<List<PermissionVO>> permissions(@RequestBody(required = false) EmptyDTO ignored) {
        return ApiResponse.ok(AdminSystemViewAssembler.toPermissionVO(rbacQueryService.permissions()));
    }

    @PostMapping("/menus/query")
    public ApiResponse<List<MenuVO>> menus(@RequestBody(required = false) EmptyDTO ignored) {
        return ApiResponse.ok(AdminSystemViewAssembler.toMenuVO(rbacQueryService.menus(StpUtil.getLoginIdAsLong())));
    }

    @PostMapping("/menus/all/query")
    @SaCheckPermission("system:menu:view")
    public ApiResponse<List<MenuVO>> allMenus(@RequestBody(required = false) EmptyDTO ignored) {
        return ApiResponse.ok(AdminSystemViewAssembler.toMenuVO(rbacQueryService.allMenus()));
    }
}
