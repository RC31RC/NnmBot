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

    /**
     * 返回{@code me}。
     *
     * @param ignored 框架回调要求传入的参数
     * @return 包含用户信息VO的响应
     */
    @PostMapping("/me")
    public ApiResponse<UserInfoVO> me(@RequestBody(required = false) EmptyDTO ignored) {
        return ApiResponse.ok(AdminAuthViewAssembler.toUserInfoVO(authService.currentUser(StpUtil.getLoginIdAsLong())));
    }

    /**
     * 返回{@code users}。
     *
     * @param request 业务输入中的用户查询
     * @return 包含页面结果的响应
     */
    @PostMapping("/users/query")
    @SaCheckPermission("system:user:view")
    public ApiResponse<PageResult<UserListVO>> users(@RequestBody UserQuery request) {
        return ApiResponse.ok(
            AdminSystemViewAssembler.toUserListVO(rbacQueryService.users(StpUtil.getLoginIdAsLong(), request.userName(),
                ObjUtil.defaultIfNull(request.current(), 1), ObjUtil.defaultIfNull(request.size(), 20))));
    }

    /**
     * 提供匹配到的角色。
     *
     * @param request 业务输入中的角色查询
     * @return 匹配到的角色
     */
    @PostMapping("/roles/query")
    @SaCheckPermission("system:role:view")
    public ApiResponse<PageResult<RoleListVO>> roles(@RequestBody RoleQuery request) {
        String keyword = CharSequenceUtil.isBlank(request.roleName()) ? request.roleCode() : request.roleName();
        return ApiResponse.ok(AdminSystemViewAssembler.toRoleListVO(rbacQueryService.roles(StpUtil.getLoginIdAsLong(),
            keyword, ObjUtil.defaultIfNull(request.current(), 1), ObjUtil.defaultIfNull(request.size(), 20))));
    }

    /**
     * 提供当前用户可用的权限。
     *
     * @param ignored 框架回调要求传入的参数
     * @return 当前用户可用的权限
     */
    @PostMapping("/permissions/query")
    @SaCheckPermission("system:role:assign")
    public ApiResponse<List<PermissionVO>> permissions(@RequestBody(required = false) EmptyDTO ignored) {
        return ApiResponse.ok(AdminSystemViewAssembler.toPermissionVO(rbacQueryService.permissions()));
    }

    /**
     * 提供符合查询范围的菜单。
     *
     * @param ignored 框架回调要求传入的参数
     * @return 符合查询范围的菜单
     */
    @PostMapping("/menus/query")
    public ApiResponse<List<MenuVO>> menus(@RequestBody(required = false) EmptyDTO ignored) {
        return ApiResponse.ok(AdminSystemViewAssembler.toMenuVO(rbacQueryService.menus(StpUtil.getLoginIdAsLong())));
    }

    /**
     * 返回全部{@code Menus}。
     *
     * @param ignored 框架回调要求传入的参数
     * @return 包含业务结果的响应
     */
    @PostMapping("/menus/all/query")
    @SaCheckPermission("system:menu:view")
    public ApiResponse<List<MenuVO>> allMenus(@RequestBody(required = false) EmptyDTO ignored) {
        return ApiResponse.ok(AdminSystemViewAssembler.toMenuVO(rbacQueryService.allMenus()));
    }
}
