package com.nnm.bot.admin.service.system.impl;

import cn.hutool.core.collection.CollUtil;
import com.nnm.bot.admin.constant.rbac.RbacErrorCode;
import com.nnm.bot.admin.constant.AdminAuthErrorCode;
import com.nnm.bot.admin.service.system.RbacHierarchyService;

import com.nnm.bot.admin.pojo.entity.system.SysRole;
import com.nnm.bot.admin.pojo.entity.system.SysUser;
import com.nnm.bot.admin.pojo.entity.system.SysMenu;
import com.nnm.bot.admin.pojo.entity.system.SysPermission;
import com.nnm.bot.admin.repository.system.SysUserRepository;
import com.nnm.bot.common.error.BusinessException;
import com.nnm.bot.common.validation.BusinessAssert;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;

import java.util.Collection;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/** 统一校验用户、角色、授权等级及权限点的管理层级。 */
@Service
public class RbacHierarchyServiceImpl implements RbacHierarchyService {

    @Resource
    private SysUserRepository sysUserRepository;

    /**
     * 返回操作人。
     *
     * @param operatorId 操作人标识
     * @return 后台用户
     */
    public SysUser operator(long operatorId) {
        return this.sysUserRepository.findWithAuthoritiesById(operatorId).filter(SysUser::isEnabled)
            .orElseThrow(() -> new BusinessException(AdminAuthErrorCode.ACCOUNT_UNAVAILABLE));
    }

    /**
     * 判断当前条件是否允许管理用户。
     *
     * @param operator 操作人
     * @param target 当前操作使用的后台用户
     * @return 当前条件是否允许管理用户
     */
    public boolean canManageUser(SysUser operator, SysUser target) {
        return !operator.getId().equals(target.getId()) && effectiveLevel(operator) > assignedLevel(target);
    }

    /**
     * 计算或读取生效层级。
     *
     * @param userId 后台用户标识
     * @return 生效层级
     */
    public int effectiveLevel(long userId) {
        return effectiveLevel(operator(userId));
    }

    /**
     * 返回{@code assignedLevels}。
     *
     * @param userIds 用户标识集合
     * @return 按键组织的整数映射
     */
    public Map<Long, Integer> assignedLevels(Collection<Long> userIds) {
        if (CollUtil.isEmpty(userIds)) {
            return Map.of();
        }
        return sysUserRepository.findAllWithRolesByIdIn(userIds).stream()
            .collect(Collectors.toUnmodifiableMap(SysUser::getId, this::assignedLevel, Math::max));
    }

    /**
     * 判断当前条件是否允许管理角色。
     *
     * @param operator 操作人
     * @param role 角色
     * @return 当前条件是否允许管理角色
     */
    public boolean canManageRole(SysUser operator, SysRole role) {
        return effectiveLevel(operator) > role.getAuthorityLevel();
    }

    /**
     * 判断当前条件是否允许{@code Assign}角色。
     *
     * @param operator 操作人
     * @param role 角色
     * @return 当前条件是否允许{@code Assign}角色
     */
    public boolean canAssignRole(SysUser operator, SysRole role) {
        return role.isEnabled() && canManageRole(operator, role);
    }

    /**
     * 校验可管理用户。
     *
     * @param operator 操作人
     * @param target 当前操作使用的后台用户
     */
    public void checkCanManageUser(SysUser operator, SysUser target) {
        BusinessAssert.isTrue(canManageUser(operator, target), RbacErrorCode.CANNOT_MANAGE_USER);
    }

    /**
     * 检查操作者是否有权限管理目标角色。
     *
     * @param operator 操作人
     * @param role 角色
     */
    public void checkCanManageRole(SysUser operator, SysRole role) {
        BusinessAssert.isTrue(canManageRole(operator, role), RbacErrorCode.CANNOT_MANAGE_ROLE);
    }

    /**
     * 校验可{@code Assign}角色集合。
     *
     * @param operator 操作人
     * @param roles 角色集合
     */
    public void checkCanAssignRoles(SysUser operator, Collection<SysRole> roles) {
        BusinessAssert.isTrue(roles.stream().allMatch(role -> canAssignRole(operator, role)),
            RbacErrorCode.CANNOT_ASSIGN_ROLE);
    }

    /**
     * 校验请求的层级。
     *
     * @param operator 操作人
     * @param authorityLevel 角色权限层级
     */
    public void checkRequestedLevel(SysUser operator, int authorityLevel) {
        BusinessAssert.isTrue(authorityLevel >= 0 && authorityLevel < effectiveLevel(operator),
            RbacErrorCode.AUTHORITY_LEVEL_DENIED);
    }

    /**
     * 校验可{@code AssignMenus}。
     *
     * @param operator 操作人
     * @param menus {@code menus}
     */
    public void checkCanAssignMenus(SysUser operator, Collection<SysMenu> menus) {
        if (isSuperAdmin(operator)) {
            return;
        }
        Set<Long> manageableMenuIds = operator.getRoles().stream().filter(SysRole::isEnabled)
            .flatMap(role -> role.getMenus().stream()).map(SysMenu::getId).collect(Collectors.toSet());
        BusinessAssert.isTrue(menus.stream().map(SysMenu::getId).allMatch(manageableMenuIds::contains),
            RbacErrorCode.CANNOT_ASSIGN_MENU);
    }

    /**
     * 校验可{@code Assign}权限集合。
     *
     * @param operator 操作人
     * @param permissions 权限集合
     */
    public void checkCanAssignPermissions(SysUser operator, Collection<SysPermission> permissions) {
        if (isSuperAdmin(operator)) {
            return;
        }
        Set<String> manageablePermissionCodes =
            operator.getRoles().stream().filter(SysRole::isEnabled).flatMap(role -> role.getPermissions().stream())
                .filter(SysPermission::isEnabled).map(SysPermission::getCode).collect(Collectors.toSet());
        BusinessAssert.isTrue(
            permissions.stream().map(SysPermission::getCode).allMatch(manageablePermissionCodes::contains),
            RbacErrorCode.CANNOT_ASSIGN_PERMISSION);
    }

    /**
     * 判断{@code Super}后台是否成立。
     *
     * @param user 用户
     * @return {@code Super}后台是否成立
     */
    private boolean isSuperAdmin(SysUser user) {
        return user.getRoles().stream().filter(SysRole::isEnabled).anyMatch(role -> "R_SUPER".equals(role.getCode()));
    }

    /**
     * 计算或读取生效层级。
     *
     * @param user 用户
     * @return 生效层级
     */
    private int effectiveLevel(SysUser user) {
        return user.getRoles().stream().filter(SysRole::isEnabled).mapToInt(SysRole::getAuthorityLevel).max().orElse(0);
    }

    /**
     * 计算或读取{@code assigned}层级。
     *
     * @param user 用户
     * @return {@code assigned}层级
     */
    private int assignedLevel(SysUser user) {
        // 已停用的高等级角色仍保护其关联账号，避免通过停用角色绕过层级约束。
        return user.getRoles().stream().mapToInt(SysRole::getAuthorityLevel).max().orElse(0);
    }
}
