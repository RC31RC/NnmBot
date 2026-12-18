package com.nnm.bot.admin.controller;

import com.nnm.bot.admin.pojo.dto.system.RoleGrantSaveDTO;
import com.nnm.bot.admin.pojo.vo.system.RoleGrantVO;
import com.nnm.bot.admin.controller.assembler.AdminSystemViewAssembler;
import cn.dev33.satoken.annotation.SaCheckPermission;
import cn.dev33.satoken.stp.StpUtil;
import com.nnm.bot.admin.pojo.dto.system.MenuSaveDTO;
import com.nnm.bot.admin.pojo.dto.system.PermissionSaveDTO;
import com.nnm.bot.admin.pojo.dto.system.RoleGrantDTO;
import com.nnm.bot.admin.pojo.dto.system.RoleSaveDTO;
import com.nnm.bot.admin.pojo.dto.system.UserRoleDTO;
import com.nnm.bot.admin.pojo.dto.system.UserSaveDTO;
import com.nnm.bot.admin.pojo.dto.system.UserStatusDTO;
import com.nnm.bot.admin.service.system.RbacManagementService;
import com.nnm.bot.common.response.ApiResponse;
import com.nnm.bot.common.web.EmptyDTO;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** 提供受权限保护的用户、角色、菜单与权限管理接口。 */
@RestController
@RequestMapping("/api/admin")
public class RbacManagementController {

    @Resource
    private RbacManagementService rbacManagementService;

    /**
     * 创建用户。
     *
     * @param request 业务输入中的用户保存
     * @return 包含长整数的响应
     */
    @PostMapping("/users")
    @SaCheckPermission("system:user:create")
    public ApiResponse<Long> createUser(@Valid @RequestBody UserSaveDTO request) {
        return ApiResponse.ok(rbacManagementService.createUser(StpUtil.getLoginIdAsLong(), request));
    }

    /**
     * 更新用户。
     *
     * @param userId 后台用户标识
     * @param request 业务输入中的用户保存
     * @return 本次操作的响应状态
     */
    @PostMapping("/users/{userId}/update")
    @SaCheckPermission("system:user:update")
    public ApiResponse<Void> updateUser(@PathVariable long userId, @Valid @RequestBody UserSaveDTO request) {
        rbacManagementService.updateUser(StpUtil.getLoginIdAsLong(), userId, request);
        return ApiResponse.ok();
    }

    /**
     * 更新用户状态。
     *
     * @param userId 后台用户标识
     * @param request 业务输入中的用户状态
     * @return 本次操作的响应状态
     */
    @PostMapping("/users/{userId}/status/update")
    @SaCheckPermission("system:user:disable")
    public ApiResponse<Void> updateUserStatus(@PathVariable long userId, @Valid @RequestBody UserStatusDTO request) {
        rbacManagementService.updateUserStatus(StpUtil.getLoginIdAsLong(), userId, request);
        return ApiResponse.ok();
    }

    /**
     * 分配用户角色集合。
     *
     * @param userId 后台用户标识
     * @param request 业务输入中的用户角色
     * @return 本次操作的响应状态
     */
    @PostMapping("/users/{userId}/roles/update")
    @SaCheckPermission("system:user:update")
    public ApiResponse<Void> assignUserRoles(@PathVariable long userId, @Valid @RequestBody UserRoleDTO request) {
        rbacManagementService.assignUserRoles(StpUtil.getLoginIdAsLong(), userId, request);
        return ApiResponse.ok();
    }

    /**
     * 创建角色。
     *
     * @param request 业务输入中的角色保存
     * @return 包含长整数的响应
     */
    @PostMapping("/roles")
    @SaCheckPermission("system:role:create")
    public ApiResponse<Long> createRole(@Valid @RequestBody RoleSaveDTO request) {
        return ApiResponse.ok(rbacManagementService.createRole(StpUtil.getLoginIdAsLong(), request));
    }

    /**
     * 更新角色。
     *
     * @param roleId 角色标识
     * @param request 业务输入中的角色保存
     * @return 本次操作的响应状态
     */
    @PostMapping("/roles/{roleId}/update")
    @SaCheckPermission("system:role:update")
    public ApiResponse<Void> updateRole(@PathVariable long roleId, @Valid @RequestBody RoleSaveDTO request) {
        rbacManagementService.updateRole(StpUtil.getLoginIdAsLong(), roleId, request);
        return ApiResponse.ok();
    }

    /**
     * 删除角色。
     *
     * @param roleId 角色标识
     * @return 本次操作的响应状态
     */
    @PostMapping("/roles/{roleId}/delete")
    @SaCheckPermission("system:role:delete")
    public ApiResponse<Void> deleteRole(@PathVariable long roleId) {
        rbacManagementService.deleteRole(StpUtil.getLoginIdAsLong(), roleId);
        return ApiResponse.ok();
    }

    /**
     * 返回角色授权。
     *
     * @param roleId 角色标识
     * @param ignored 框架回调要求传入的参数
     * @return 包含角色授权VO的响应
     */
    @PostMapping("/roles/{roleId}/grants/query")
    @SaCheckPermission("system:role:assign")
    public ApiResponse<RoleGrantVO> roleGrants(@PathVariable long roleId,
        @RequestBody(required = false) EmptyDTO ignored) {
        return ApiResponse.ok(AdminSystemViewAssembler
            .toRoleGrantVO(rbacManagementService.roleGrants(StpUtil.getLoginIdAsLong(), roleId)));
    }

    /**
     * 分配角色授权。
     *
     * @param roleId 角色标识
     * @param request 业务输入中的角色授权保存
     * @return 本次操作的响应状态
     */
    @PostMapping("/roles/{roleId}/grants/update")
    @SaCheckPermission("system:role:assign")
    public ApiResponse<Void> assignRoleGrants(@PathVariable long roleId, @Valid @RequestBody RoleGrantSaveDTO request) {
        rbacManagementService.assignRoleGrants(StpUtil.getLoginIdAsLong(), roleId, request);
        return ApiResponse.ok();
    }

    /**
     * 创建菜单。
     *
     * @param request 业务输入中的菜单保存
     * @return 包含长整数的响应
     */
    @PostMapping("/menus")
    @SaCheckPermission("system:menu:create")
    public ApiResponse<Long> createMenu(@Valid @RequestBody MenuSaveDTO request) {
        return ApiResponse.ok(rbacManagementService.createMenu(request));
    }

    /**
     * 更新菜单。
     *
     * @param menuId 菜单标识
     * @param request 业务输入中的菜单保存
     * @return 本次操作的响应状态
     */
    @PostMapping("/menus/{menuId}/update")
    @SaCheckPermission("system:menu:update")
    public ApiResponse<Void> updateMenu(@PathVariable long menuId, @Valid @RequestBody MenuSaveDTO request) {
        rbacManagementService.updateMenu(menuId, request);
        return ApiResponse.ok();
    }

    /**
     * 删除菜单。
     *
     * @param menuId 菜单标识
     * @return 本次操作的响应状态
     */
    @PostMapping("/menus/{menuId}/delete")
    @SaCheckPermission("system:menu:delete")
    public ApiResponse<Void> deleteMenu(@PathVariable long menuId) {
        rbacManagementService.deleteMenu(menuId);
        return ApiResponse.ok();
    }

    /**
     * 创建权限。
     *
     * @param request 业务输入中的权限保存
     * @return 包含长整数的响应
     */
    @PostMapping("/permissions")
    @SaCheckPermission("system:menu:create")
    public ApiResponse<Long> createPermission(@Valid @RequestBody PermissionSaveDTO request) {
        return ApiResponse.ok(rbacManagementService.createPermission(request));
    }

    /**
     * 更新权限。
     *
     * @param permissionId 权限标识
     * @param request 业务输入中的权限保存
     * @return 本次操作的响应状态
     */
    @PostMapping("/permissions/{permissionId}/update")
    @SaCheckPermission("system:menu:update")
    public ApiResponse<Void> updatePermission(@PathVariable long permissionId,
        @Valid @RequestBody PermissionSaveDTO request) {
        rbacManagementService.updatePermission(permissionId, request);
        return ApiResponse.ok();
    }

    /**
     * 删除权限。
     *
     * @param permissionId 权限标识
     * @return 本次操作的响应状态
     */
    @PostMapping("/permissions/{permissionId}/delete")
    @SaCheckPermission("system:menu:delete")
    public ApiResponse<Void> deletePermission(@PathVariable long permissionId) {
        rbacManagementService.deletePermission(permissionId);
        return ApiResponse.ok();
    }
}
