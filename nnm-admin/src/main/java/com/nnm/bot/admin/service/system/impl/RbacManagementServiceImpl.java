package com.nnm.bot.admin.service.system.impl;

import cn.hutool.core.text.CharSequenceUtil;

import com.nnm.bot.admin.constant.rbac.RbacErrorCode;
import com.nnm.bot.admin.pojo.dto.system.RoleGrantSaveDTO;
import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.ObjUtil;

import cn.dev33.satoken.stp.StpUtil;
import com.nnm.bot.admin.pojo.entity.system.SysMenu;
import com.nnm.bot.admin.pojo.entity.system.SysPermission;
import com.nnm.bot.admin.pojo.entity.system.SysRole;
import com.nnm.bot.admin.pojo.entity.system.SysUser;
import com.nnm.bot.admin.pojo.dto.system.MenuSaveDTO;
import com.nnm.bot.admin.pojo.dto.system.PermissionSaveDTO;
import com.nnm.bot.admin.pojo.dto.system.RoleGrantDTO;
import com.nnm.bot.admin.pojo.dto.system.RoleSaveDTO;
import com.nnm.bot.admin.pojo.dto.system.UserRoleDTO;
import com.nnm.bot.admin.pojo.dto.system.UserSaveDTO;
import com.nnm.bot.admin.constant.AdminAuthErrorCode;
import com.nnm.bot.admin.pojo.dto.system.UserStatusDTO;
import com.nnm.bot.admin.repository.system.SysMenuRepository;
import com.nnm.bot.admin.repository.system.SysPermissionRepository;
import com.nnm.bot.admin.repository.system.SysRoleRepository;
import com.nnm.bot.admin.repository.system.SysUserRepository;
import com.nnm.bot.admin.service.system.OperationAuditService;
import com.nnm.bot.admin.service.system.RbacHierarchyService;
import com.nnm.bot.admin.service.system.RbacManagementService;
import com.nnm.bot.admin.service.system.RbacQueryService;
import com.nnm.bot.common.error.BusinessException;
import com.nnm.bot.common.transaction.AfterCommitExecutor;
import com.nnm.bot.common.validation.BusinessAssert;
import jakarta.annotation.Resource;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/** 在管理范围校验后事务化修改 RBAC 用户、角色、菜单和权限点。 */
@Service
public class RbacManagementServiceImpl implements RbacManagementService {

    @Resource
    private SysUserRepository userRepository;
    @Resource
    private SysRoleRepository roleRepository;
    @Resource
    private SysMenuRepository menuRepository;
    @Resource
    private SysPermissionRepository permissionRepository;
    @Resource
    private PasswordEncoder passwordEncoder;
    @Resource
    private RbacQueryService queryService;
    @Resource
    private OperationAuditService auditService;
    @Resource
    private RbacHierarchyService hierarchyService;
    /** 在用户的修改提交后撤销登录会话。 */
    @Resource
    private AfterCommitExecutor afterCommit;

    /**
     * 创建用户。
     *
     * @param operatorId 操作人标识
     * @param userSave 用户保存
     * @return 创建用户
     */
    @Override
    @Transactional
    public long createUser(long operatorId, UserSaveDTO userSave) {
        String username = CharSequenceUtil.trim(userSave.userName());
        BusinessAssert.isFalse(userRepository.existsByUsernameIgnoreCase(username), RbacErrorCode.USERNAME_CONFLICT);
        BusinessAssert.notBlank(userSave.password(), RbacErrorCode.PASSWORD_REQUIRED);

        SysUser operator = hierarchyService.operator(operatorId);
        Set<SysRole> roles = resolveRoles(userSave.roleCodes());
        hierarchyService.checkCanAssignRoles(operator, roles);

        SysUser user = new SysUser();
        user.setUsername(username);
        user.setPassword(passwordEncoder.encode(userSave.password()));
        applyUser(user, userSave);
        user.getRoles().addAll(roles);
        userRepository.save(user);
        auditService.record("USER_CREATE", "USER", user.getId(), "创建用户 " + username);
        return user.getId();
    }

    /**
     * 更新用户。
     *
     * @param operatorId 操作人标识
     * @param userId 后台用户标识
     * @param request 业务输入中的用户保存
     */
    @Override
    @Transactional
    public void updateUser(long operatorId, long userId, UserSaveDTO request) {
        SysUser operator = hierarchyService.operator(operatorId);
        SysUser user = user(userId);
        hierarchyService.checkCanManageUser(operator, user);
        String username = CharSequenceUtil.trim(request.userName());
        userRepository.findByUsernameIgnoreCase(username).filter(existing -> !existing.getId().equals(userId))
            .ifPresent(existing -> {
                throw new BusinessException(RbacErrorCode.USERNAME_CONFLICT);
            });

        boolean passwordChanged = CharSequenceUtil.isNotBlank(request.password());
        boolean disabling = Boolean.FALSE.equals(request.enabled());
        BusinessAssert.isFalse(operatorId == userId && disabling, RbacErrorCode.CANNOT_DISABLE_SELF);
        user.setUsername(username);
        if (passwordChanged) {
            user.setPassword(passwordEncoder.encode(request.password()));
        }
        applyUser(user, request);
        if (ObjUtil.isNotNull(request.roleCodes())) {
            Set<SysRole> roles = resolveRoles(request.roleCodes());
            hierarchyService.checkCanAssignRoles(operator, roles);
            user.getRoles().clear();
            user.getRoles().addAll(roles);
        }
        userRepository.save(user);
        if (passwordChanged || disabling) {
            revokeSessionsAfterCommit(userId);
        }
        auditService.record("USER_UPDATE", "USER", userId, "修改用户 " + username);
    }

    /**
     * 更新用户状态。
     *
     * @param operatorId 操作人标识
     * @param userId 后台用户标识
     * @param userStatus 用户状态
     */
    @Override
    @Transactional
    public void updateUserStatus(long operatorId, long userId, UserStatusDTO userStatus) {
        BusinessAssert.isFalse(operatorId == userId && !userStatus.enabled(), RbacErrorCode.CANNOT_DISABLE_SELF);
        SysUser operator = hierarchyService.operator(operatorId);
        SysUser user = user(userId);
        hierarchyService.checkCanManageUser(operator, user);
        user.setEnabled(userStatus.enabled());
        userRepository.save(user);
        if (!userStatus.enabled()) {
            revokeSessionsAfterCommit(userId);
        }
        auditService.record(userStatus.enabled() ? "USER_ENABLE" : "USER_DISABLE", "USER", userId,
            userStatus.enabled() ? "启用用户" : "禁用用户");
    }

    /**
     * 事务提交后撤销受权限或账号变更影响的会话。
     *
     * @param userId 后台用户标识
     */
    private void revokeSessionsAfterCommit(long userId) {
        afterCommit.execute(() -> StpUtil.getStpLogic().logout(userId));
    }

    /**
     * 分配用户角色集合。
     *
     * @param operatorId 操作人标识
     * @param userId 后台用户标识
     * @param userRole 用户角色
     */
    @Override
    @Transactional
    public void assignUserRoles(long operatorId, long userId, UserRoleDTO userRole) {
        SysUser operator = hierarchyService.operator(operatorId);
        SysUser user = user(userId);
        hierarchyService.checkCanManageUser(operator, user);
        Set<SysRole> roles = resolveRoles(userRole.roleCodes());
        hierarchyService.checkCanAssignRoles(operator, roles);
        user.getRoles().clear();
        user.getRoles().addAll(roles);
        userRepository.save(user);
        auditService.record("USER_ROLE_ASSIGN", "USER", userId, "分配角色 " + userRole.roleCodes());
    }

    /**
     * 创建角色。
     *
     * @param operatorId 操作人标识
     * @param roleSave 角色保存
     * @return 创建角色
     */
    @Override
    @Transactional
    public long createRole(long operatorId, RoleSaveDTO roleSave) {
        SysUser operator = hierarchyService.operator(operatorId);
        int authorityLevel = requestedAuthorityLevel(roleSave, 0);
        hierarchyService.checkRequestedLevel(operator, authorityLevel);
        String code = CharSequenceUtil.trim(roleSave.roleCode());
        if (roleRepository.existsByCodeIgnoreCase(code)) {
            throw new BusinessException(RbacErrorCode.ROLE_CODE_CONFLICT);
        }
        SysRole role = new SysRole();
        applyRole(role, roleSave, authorityLevel);
        roleRepository.save(role);
        auditService.record("ROLE_CREATE", "ROLE", role.getId(), "创建角色 " + code);
        return role.getId();
    }

    /**
     * 更新角色。
     *
     * @param operatorId 操作人标识
     * @param roleId 角色标识
     * @param request 业务输入中的角色保存
     */
    @Override
    @Transactional
    public void updateRole(long operatorId, long roleId, RoleSaveDTO request) {
        SysUser operator = hierarchyService.operator(operatorId);
        SysRole role = role(roleId);
        hierarchyService.checkCanManageRole(operator, role);
        int authorityLevel = requestedAuthorityLevel(request, role.getAuthorityLevel());
        hierarchyService.checkRequestedLevel(operator, authorityLevel);
        String code = CharSequenceUtil.trim(request.roleCode());
        roleRepository.findByCode(code).filter(existing -> !existing.getId().equals(roleId)).ifPresent(existing -> {
            throw new BusinessException(RbacErrorCode.ROLE_CODE_CONFLICT);
        });
        applyRole(role, request, authorityLevel);
        roleRepository.save(role);
        auditService.record("ROLE_UPDATE", "ROLE", roleId, "修改角色 " + code);
    }

    /**
     * 删除角色。
     *
     * @param operatorId 操作人标识
     * @param roleId 角色标识
     */
    @Override
    @Transactional
    public void deleteRole(long operatorId, long roleId) {
        SysUser operator = hierarchyService.operator(operatorId);
        SysRole role = role(roleId);
        hierarchyService.checkCanManageRole(operator, role);
        if ("R_SUPER".equals(role.getCode())) {
            throw new BusinessException(RbacErrorCode.SUPER_ROLE_PROTECTED);
        }
        if (!userRepository.findAllByRoles_Id(roleId).isEmpty()) {
            throw new BusinessException(RbacErrorCode.ROLE_IN_USE);
        }
        roleRepository.delete(role);
        auditService.record("ROLE_DELETE", "ROLE", roleId, "删除角色 " + role.getCode());
    }

    /**
     * 返回角色授权。
     *
     * @param operatorId 操作人标识
     * @param roleId 角色标识
     * @return 角色授权
     */
    @Override
    public RoleGrantDTO roleGrants(long operatorId, long roleId) {
        SysUser operator = hierarchyService.operator(operatorId);
        SysRole role = roleRepository.findWithGrantsById(roleId)
            .orElseThrow(() -> new BusinessException(RbacErrorCode.ROLE_NOT_FOUND));
        hierarchyService.checkCanManageRole(operator, role);
        return new RoleGrantDTO(queryService.allMenus(),
            role.getMenus().stream().map(SysMenu::getId).collect(Collectors.toSet()),
            role.getPermissions().stream().map(SysPermission::getId).collect(Collectors.toSet()));
    }

    /**
     * 分配角色授权。
     *
     * @param operatorId 操作人标识
     * @param roleId 角色标识
     * @param roleGrantSave 角色授权保存
     */
    @Override
    @Transactional
    public void assignRoleGrants(long operatorId, long roleId, RoleGrantSaveDTO roleGrantSave) {
        SysUser operator = hierarchyService.operator(operatorId);
        SysRole role = role(roleId);
        hierarchyService.checkCanManageRole(operator, role);
        Set<SysMenu> menus =
            loadAll(menuRepository.findAllById(roleGrantSave.menuIds()), roleGrantSave.menuIds(), "菜单");
        Set<SysPermission> permissions = loadAll(permissionRepository.findAllById(roleGrantSave.permissionIds()),
            roleGrantSave.permissionIds(), "权限");
        hierarchyService.checkCanAssignMenus(operator, menus);
        hierarchyService.checkCanAssignPermissions(operator, permissions);
        role.getMenus().clear();
        role.getMenus().addAll(menus);
        role.getPermissions().clear();
        role.getPermissions().addAll(permissions);
        roleRepository.save(role);
        auditService.record("ROLE_GRANT_ASSIGN", "ROLE", roleId,
            "分配菜单 " + roleGrantSave.menuIds() + "，权限 " + roleGrantSave.permissionIds());
    }

    /**
     * 创建菜单。
     *
     * @param menuSave 菜单保存
     * @return 创建菜单
     */
    @Override
    @Transactional
    public long createMenu(MenuSaveDTO menuSave) {
        if (menuRepository.existsByNameIgnoreCase(CharSequenceUtil.trim(menuSave.name()))) {
            throw new BusinessException(RbacErrorCode.MENU_CODE_CONFLICT);
        }
        validateParent(menuSave.parentId(), null);
        SysMenu menu = new SysMenu();
        applyMenu(menu, menuSave);
        menuRepository.save(menu);
        auditService.record("MENU_CREATE", "MENU", menu.getId(), "创建菜单 " + menu.getName());
        return menu.getId();
    }

    /**
     * 更新菜单。
     *
     * @param menuId 菜单标识
     * @param request 业务输入中的菜单保存
     */
    @Override
    @Transactional
    public void updateMenu(long menuId, MenuSaveDTO request) {
        SysMenu menu = menu(menuId);
        menuRepository.findByName(CharSequenceUtil.trim(request.name()))
            .filter(existing -> !existing.getId().equals(menuId)).ifPresent(existing -> {
                throw new BusinessException(RbacErrorCode.MENU_CODE_CONFLICT);
            });
        validateParent(request.parentId(), menuId);
        applyMenu(menu, request);
        menuRepository.save(menu);
        auditService.record("MENU_UPDATE", "MENU", menuId, "修改菜单 " + menu.getName());
    }

    /**
     * 删除菜单。
     *
     * @param menuId 菜单标识
     */
    @Override
    @Transactional
    public void deleteMenu(long menuId) {
        SysMenu menu = menu(menuId);
        if (menuRepository.existsByParentId(menuId)) {
            throw new BusinessException(RbacErrorCode.MENU_HAS_CHILDREN);
        }
        if (permissionRepository.existsByMenuId(menuId)) {
            throw new BusinessException(RbacErrorCode.MENU_HAS_PERMISSIONS);
        }
        List<SysRole> roles = roleRepository.findAll();
        roles.forEach(role -> role.getMenus().removeIf(item -> item.getId().equals(menuId)));
        roleRepository.saveAll(roles);
        menuRepository.delete(menu);
        auditService.record("MENU_DELETE", "MENU", menuId, "删除菜单 " + menu.getName());
    }

    /**
     * 创建权限。
     *
     * @param permissionSave 权限保存
     * @return 创建权限
     */
    @Override
    @Transactional
    public long createPermission(PermissionSaveDTO permissionSave) {
        if (permissionRepository.existsByCodeIgnoreCase(CharSequenceUtil.trim(permissionSave.code()))) {
            throw new BusinessException(RbacErrorCode.PERMISSION_CODE_CONFLICT);
        }
        menu(permissionSave.menuId());
        SysPermission permission = new SysPermission();
        applyPermission(permission, permissionSave);
        permissionRepository.save(permission);
        auditService.record("PERMISSION_CREATE", "PERMISSION", permission.getId(), "创建权限 " + permission.getCode());
        return permission.getId();
    }

    /**
     * 更新权限。
     *
     * @param permissionId 权限标识
     * @param request 业务输入中的权限保存
     */
    @Override
    @Transactional
    public void updatePermission(long permissionId, PermissionSaveDTO request) {
        SysPermission permission = permission(permissionId);
        permissionRepository.findByCode(CharSequenceUtil.trim(request.code()))
            .filter(existing -> !existing.getId().equals(permissionId)).ifPresent(existing -> {
                throw new BusinessException(RbacErrorCode.PERMISSION_CODE_CONFLICT);
            });
        menu(request.menuId());
        applyPermission(permission, request);
        permissionRepository.save(permission);
        auditService.record("PERMISSION_UPDATE", "PERMISSION", permissionId, "修改权限 " + permission.getCode());
    }

    /**
     * 删除权限。
     *
     * @param permissionId 权限标识
     */
    @Override
    @Transactional
    public void deletePermission(long permissionId) {
        SysPermission permission = permission(permissionId);
        List<SysRole> roles = roleRepository.findAll();
        roles.forEach(role -> role.getPermissions().removeIf(item -> item.getId().equals(permissionId)));
        roleRepository.saveAll(roles);
        permissionRepository.delete(permission);
        auditService.record("PERMISSION_DELETE", "PERMISSION", permissionId, "删除权限 " + permission.getCode());
    }

    /**
     * 应用用户。
     *
     * @param user 用户
     * @param request 业务输入中的用户保存
     */
    private void applyUser(SysUser user, UserSaveDTO request) {
        user.setNickname(trimToNull(request.nickName()));
        user.setPhone(trimToNull(request.userPhone()));
        user.setEmail(trimToNull(request.userEmail()));
        user.setGender(trimToNull(request.userGender()));
        if (request.qqNumber() != null) {
            String number = trimToNull(request.qqNumber());
            if (number != null) {
                BusinessAssert
                    .isTrue(
                        userRepository.findWithRolesByQqNumber(number)
                            .filter(other -> !other.getId().equals(user.getId())).isEmpty(),
                        AdminAuthErrorCode.QQ_IDENTITY_ALREADY_BOUND);
            }
            user.setQqNumber(number);
        }
        if (ObjUtil.isNotNull(request.enabled())) {
            user.setEnabled(request.enabled());
        }
    }

    /**
     * 应用角色。
     *
     * @param role 角色
     * @param request 业务输入中的角色保存
     * @param authorityLevel 角色权限层级
     */
    private void applyRole(SysRole role, RoleSaveDTO request, int authorityLevel) {
        role.setName(CharSequenceUtil.trim(request.roleName()));
        role.setCode(CharSequenceUtil.trim(request.roleCode()));
        role.setDescription(trimToNull(request.description()));
        role.setEnabled(request.enabled());
        role.setDataScope(request.dataScope());
        role.setAuthorityLevel(authorityLevel);
    }

    /**
     * 确定待保存角色分配对应的权限层级。
     *
     * @param request 业务输入中的角色保存
     * @param defaultLevel 默认层级
     * @return 请求的角色权限层级
     */
    private int requestedAuthorityLevel(RoleSaveDTO request, int defaultLevel) {
        return ObjUtil.isNull(request.authorityLevel()) ? defaultLevel : request.authorityLevel();
    }

    /**
     * 应用菜单。
     *
     * @param menu 菜单
     * @param request 业务输入中的菜单保存
     */
    private void applyMenu(SysMenu menu, MenuSaveDTO request) {
        menu.setParentId(request.parentId());
        menu.setName(CharSequenceUtil.trim(request.name()));
        menu.setPath(CharSequenceUtil.trim(request.path()));
        menu.setComponent(trimToNull(request.component()));
        menu.setTitle(CharSequenceUtil.trim(request.title()));
        menu.setIcon(trimToNull(request.icon()));
        menu.setSortOrder(request.sortOrder());
        menu.setKeepAlive(request.keepAlive());
        menu.setVisible(request.visible());
        menu.setEnabled(request.enabled());
    }

    /**
     * 应用权限。
     *
     * @param permission 权限
     * @param request 业务输入中的权限保存
     */
    private void applyPermission(SysPermission permission, PermissionSaveDTO request) {
        permission.setMenuId(request.menuId());
        permission.setCode(CharSequenceUtil.trim(request.code()));
        permission.setName(CharSequenceUtil.trim(request.name()));
        permission.setType(request.type());
        permission.setEnabled(request.enabled());
    }

    /**
     * 解析角色集合。
     *
     * @param roleCodes 角色编码集合
     * @return 匹配到的后台角色集合
     */
    private Set<SysRole> resolveRoles(Collection<String> roleCodes) {
        if (CollUtil.isEmpty(roleCodes)) {
            return new LinkedHashSet<>();
        }
        Set<String> codes = roleCodes.stream().filter(Objects::nonNull).map(CharSequenceUtil::trim)
            .filter(CharSequenceUtil::isNotEmpty).collect(Collectors.toSet());
        Set<SysRole> roles = roleRepository.findAll().stream().filter(role -> codes.contains(role.getCode()))
            .collect(Collectors.toCollection(LinkedHashSet::new));
        if (roles.size() != codes.size()) {
            throw new BusinessException(RbacErrorCode.ROLE_CODE_UNKNOWN);
        }
        return roles;
    }

    /**
     * 加载当前范围内的所有RBAC管理。
     *
     * @param values 值集合
     * @param ids 标识集合
     * @param type 类型
     * @return 匹配到的T集合
     */
    private <T> Set<T> loadAll(List<T> values, Set<Long> ids, String type) {
        if (values.size() != new HashSet<>(ids).size()) {
            throw new BusinessException(RbacErrorCode.INVALID_REFERENCE_LIST);
        }
        return new LinkedHashSet<>(values);
    }

    /**
     * 校验父级。
     *
     * @param parentId 父级标识
     * @param menuId 菜单标识
     */
    private void validateParent(Long parentId, Long menuId) {
        if (ObjUtil.isNull(parentId)) {
            return;
        }
        if (Objects.equals(parentId, menuId)) {
            throw new BusinessException(RbacErrorCode.MENU_SELF_PARENT);
        }
        SysMenu parent = menu(parentId);
        Set<Long> visited = new HashSet<>();
        while (ObjUtil.isNotNull(parent.getParentId())) {
            if (!visited.add(parent.getId()) || Objects.equals(parent.getParentId(), menuId)) {
                throw new BusinessException(RbacErrorCode.MENU_PARENT_CYCLE);
            }
            parent = menu(parent.getParentId());
        }
    }

    /**
     * 返回用户。
     *
     * @param id 目标RBAC管理的标识
     * @return 后台用户
     */
    private SysUser user(long id) {
        return userRepository.findWithAuthoritiesById(id)
            .orElseThrow(() -> new BusinessException(RbacErrorCode.USER_NOT_FOUND));
    }

    /**
     * 返回角色。
     *
     * @param id 目标RBAC管理的标识
     * @return 后台角色
     */
    private SysRole role(long id) {
        return roleRepository.findById(id).orElseThrow(() -> new BusinessException(RbacErrorCode.ROLE_NOT_FOUND));
    }

    /**
     * 返回菜单。
     *
     * @param id 目标RBAC管理的标识
     * @return 后台菜单
     */
    private SysMenu menu(long id) {
        return menuRepository.findById(id).orElseThrow(() -> new BusinessException(RbacErrorCode.MENU_NOT_FOUND));
    }

    /**
     * 返回权限。
     *
     * @param id 目标RBAC管理的标识
     * @return 后台权限
     */
    private SysPermission permission(long id) {
        return permissionRepository.findById(id)
            .orElseThrow(() -> new BusinessException(RbacErrorCode.PERMISSION_NOT_FOUND));
    }

    /**
     * 去除边界空白到空值。
     *
     * @param value 本次操作接收的值
     * @return 将空白值修剪并归一为空值文本
     */
    private String trimToNull(String value) {
        return CharSequenceUtil.isBlank(value) ? null : CharSequenceUtil.trim(value);
    }
}
