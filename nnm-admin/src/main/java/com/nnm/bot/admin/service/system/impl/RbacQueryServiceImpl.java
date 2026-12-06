package com.nnm.bot.admin.service.system.impl;

import cn.hutool.core.text.CharSequenceUtil;

import com.nnm.bot.admin.constant.AdminAuthErrorCode;
import com.nnm.bot.admin.repository.system.SysUserRepository.IdOnly;
import cn.hutool.core.util.ObjUtil;

import com.nnm.bot.admin.constant.rbac.DataScope;
import com.nnm.bot.admin.pojo.entity.system.SysMenu;
import com.nnm.bot.admin.pojo.entity.system.SysPermission;
import com.nnm.bot.admin.pojo.entity.system.SysRole;
import com.nnm.bot.admin.pojo.entity.system.SysUser;
import com.nnm.bot.admin.pojo.dto.system.AuthDTO;
import com.nnm.bot.admin.pojo.dto.system.MenuDTO;
import com.nnm.bot.admin.pojo.dto.system.MenuMetaDTO;
import com.nnm.bot.admin.pojo.dto.system.PermissionDTO;
import com.nnm.bot.admin.pojo.dto.system.RoleListDTO;
import com.nnm.bot.admin.pojo.dto.system.UserListDTO;
import com.nnm.bot.admin.repository.system.SysPermissionRepository;
import com.nnm.bot.admin.repository.system.SysRoleRepository;
import com.nnm.bot.admin.repository.system.SysUserRepository;
import com.nnm.bot.admin.repository.system.SysMenuRepository;
import com.nnm.bot.admin.service.system.RbacHierarchyService;
import com.nnm.bot.admin.service.system.RbacQueryService;
import com.nnm.bot.common.error.BusinessException;
import com.nnm.bot.common.response.PageResult;
import jakarta.annotation.Resource;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/** 按操作人数据范围组装 RBAC 管理端查询结果。 */
@Service
public class RbacQueryServiceImpl implements RbacQueryService {

    @Resource
    private SysUserRepository userRepository;
    @Resource
    private SysRoleRepository roleRepository;
    @Resource
    private SysPermissionRepository permissionRepository;
    @Resource
    private SysMenuRepository menuRepository;
    @Resource
    private RbacHierarchyService hierarchyService;

    /**
     * 返回{@code users}。
     *
     * @param operatorId 操作人标识
     * @param username 用户名
     * @param current 当前
     * @param size 本次处理的数据规模
     * @return 带总条目数的当前页结果
     */
    @Override
    public PageResult<UserListDTO> users(long operatorId, String username, int current, int size) {
        SysUser operator = userRepository.findWithAuthoritiesById(operatorId).filter(SysUser::isEnabled)
            .orElseThrow(() -> new BusinessException(AdminAuthErrorCode.ACCOUNT_UNAVAILABLE));
        boolean canViewAll = operator.getRoles().stream().filter(SysRole::isEnabled)
            .anyMatch(role -> role.getDataScope() == DataScope.ALL);
        if (!canViewAll) {
            boolean matches = ObjUtil.isNull(username) || CharSequenceUtil.isBlank(username)
                || operator.getUsername().toLowerCase().contains(CharSequenceUtil.trim(username).toLowerCase());
            List<UserListDTO> records = current <= 1 && matches ? List.of(toUserItem(operator, operator)) : List.of();
            return PageResult.of(records, Math.max(current, 1), Math.min(Math.max(size, 1), 100), matches ? 1 : 0);
        }

        PageRequest pageable = pageable(current, size, "createdAt");
        Page<IdOnly> page = CharSequenceUtil.isBlank(username) ? userRepository.findPageBy(pageable)
            : userRepository.findPageByUsernameContainingIgnoreCase(CharSequenceUtil.trim(username), pageable);

        List<Long> userIds = page.getContent().stream().map(SysUserRepository.IdOnly::getId).toList();
        Map<Long, SysUser> usersById = userRepository.findPageDetailsByIdIn(userIds).stream()
            .collect(Collectors.toMap(SysUser::getId, user -> user));
        List<UserListDTO> records = userIds.stream().map(usersById::get).filter(Objects::nonNull)
            .map(user -> toUserItem(user, operator)).toList();
        return PageResult.of(records, page.getNumber() + 1, page.getSize(), page.getTotalElements());
    }

    /**
     * 提供匹配到的角色。
     *
     * @param operatorId 操作人标识
     * @param keyword 关键词
     * @param current 当前
     * @param size 本次处理的数据规模
     * @return 匹配到的角色
     */
    @Override
    public PageResult<RoleListDTO> roles(long operatorId, String keyword, int current, int size) {
        SysUser operator = hierarchyService.operator(operatorId);
        PageRequest pageable = pageable(current, size, "createdAt");
        Page<SysRole> page = CharSequenceUtil.isBlank(keyword) ? roleRepository.findAll(pageable)
            : roleRepository.findByNameContainingIgnoreCaseOrCodeContainingIgnoreCase(CharSequenceUtil.trim(keyword),
                CharSequenceUtil.trim(keyword), pageable);

        List<RoleListDTO> records = page.getContent().stream()
            .map(role -> new RoleListDTO(role.getId(), role.getName(), role.getCode(), role.getDescription(),
                role.isEnabled(), role.getDataScope().name(), role.getAuthorityLevel(),
                hierarchyService.canManageRole(operator, role), hierarchyService.canAssignRole(operator, role),
                role.getCreatedAt()))
            .toList();
        return PageResult.of(records, page.getNumber() + 1, page.getSize(), page.getTotalElements());
    }

    /**
     * 提供当前用户可用的权限。
     *
     * @return 当前用户可用的权限
     */
    @Override
    public List<PermissionDTO> permissions() {
        return permissionRepository
            .findAllByOrderByCodeAsc().stream().map(permission -> new PermissionDTO(permission.getId(),
                permission.getCode(), permission.getName(), permission.getType().name(), permission.isEnabled()))
            .toList();
    }

    /**
     * 提供符合查询范围的菜单。
     *
     * @param userId 后台用户标识
     * @return 符合查询范围的菜单
     */
    @Override
    public List<MenuDTO> menus(long userId) {
        SysUser user = userRepository.findWithAuthoritiesById(userId).filter(SysUser::isEnabled)
            .orElseThrow(() -> new BusinessException(AdminAuthErrorCode.ACCOUNT_UNAVAILABLE));

        Set<SysMenu> menus = user.getRoles().stream().filter(SysRole::isEnabled)
            .flatMap(role -> role.getMenus().stream()).filter(SysMenu::isEnabled).collect(Collectors.toSet());

        Set<String> grantedPermissionCodes =
            user.getRoles().stream().filter(SysRole::isEnabled).flatMap(role -> role.getPermissions().stream())
                .filter(SysPermission::isEnabled).map(SysPermission::getCode).collect(Collectors.toSet());

        Map<Long,
            List<SysPermission>> permissionsByMenu = permissionRepository.findAllByOrderByCodeAsc().stream()
                .filter(SysPermission::isEnabled).filter(permission -> ObjUtil.isNotNull(permission.getMenuId()))
                .filter(permission -> grantedPermissionCodes.contains(permission.getCode()))
                .collect(Collectors.groupingBy(SysPermission::getMenuId));

        Map<Long, List<SysMenu>> childrenByParent = menus.stream().filter(menu -> ObjUtil.isNotNull(menu.getParentId()))
            .collect(Collectors.groupingBy(SysMenu::getParentId));

        return menus.stream()
            .filter(menu -> ObjUtil.isNull(menu.getParentId())
                || menus.stream().noneMatch(parent -> Objects.equals(parent.getId(), menu.getParentId())))
            .sorted(menuComparator()).map(menu -> toMenuItem(menu, childrenByParent, permissionsByMenu)).toList();
    }

    /**
     * 返回符合当前条件的全部{@code Menus}集合。
     *
     * @return 匹配到的菜单DTO列表
     */
    @Override
    public List<MenuDTO> allMenus() {
        Set<SysMenu> menus = Set.copyOf(menuRepository.findAllByOrderBySortOrderAscIdAsc());
        Map<Long,
            List<SysPermission>> permissionsByMenu = permissionRepository.findAllByOrderByCodeAsc().stream()
                .filter(permission -> ObjUtil.isNotNull(permission.getMenuId()))
                .collect(Collectors.groupingBy(SysPermission::getMenuId));
        Map<Long, List<SysMenu>> childrenByParent = menus.stream().filter(menu -> ObjUtil.isNotNull(menu.getParentId()))
            .collect(Collectors.groupingBy(SysMenu::getParentId));
        return menus.stream()
            .filter(menu -> ObjUtil.isNull(menu.getParentId())
                || menus.stream().noneMatch(parent -> Objects.equals(parent.getId(), menu.getParentId())))
            .sorted(menuComparator()).map(menu -> toMenuItem(menu, childrenByParent, permissionsByMenu)).toList();
    }

    /**
     * 将当前数据转换为菜单条目。
     *
     * @param menu 菜单
     * @param childrenByParent {@code children}按父级
     * @param permissionsByMenu 权限集合按菜单
     * @return 菜单
     */
    private MenuDTO toMenuItem(SysMenu menu, Map<Long, List<SysMenu>> childrenByParent,
        Map<Long, List<SysPermission>> permissionsByMenu) {
        List<AuthDTO> authList = permissionsByMenu.getOrDefault(menu.getId(), List.of()).stream()
            .map(permission -> new AuthDTO(permission.getId(), permission.getName(), permission.getCode(),
                permission.isEnabled()))
            .toList();
        List<MenuDTO> children = childrenByParent.getOrDefault(menu.getId(), List.of()).stream()
            .sorted(menuComparator()).map(child -> toMenuItem(child, childrenByParent, permissionsByMenu)).toList();

        return new MenuDTO(menu.getId(), menu.getParentId(), menu.getPath(), menu.getName(), menu.getComponent(),
            new MenuMetaDTO(menu.getTitle(), menu.getIcon(), menu.isKeepAlive(), menu.isFixedTab(), menu.isHideTab(),
                menu.isFullPage(), menu.isIframe(), menu.getLink(), menu.getActivePath(), menu.getTextBadge(),
                menu.getSortOrder(), menu.isEnabled(), !menu.isVisible(), authList.isEmpty() ? null : authList),
            children.isEmpty() ? null : children);
    }

    /**
     * 返回{@code pageable}。
     *
     * @param current 当前
     * @param size 本次处理的数据规模
     * @param sortProperty 排序属性
     * @return 页面请求
     */
    private PageRequest pageable(int current, int size, String sortProperty) {
        int page = Math.max(current, 1) - 1;
        int pageSize = Math.min(Math.max(size, 1), 100);
        return PageRequest.of(page, pageSize, Sort.by(Sort.Direction.DESC, sortProperty));
    }

    /**
     * 返回菜单{@code Comparator}。
     *
     * @return {@code Comparator}
     */
    private Comparator<SysMenu> menuComparator() {
        return Comparator.comparingInt(SysMenu::getSortOrder).thenComparing(SysMenu::getId);
    }

    /**
     * 将当前数据转换为用户条目。
     *
     * @param user 用户
     * @param operator 操作人
     * @return 用户列表
     */
    private UserListDTO toUserItem(SysUser user, SysUser operator) {
        return new UserListDTO(user.getId(), user.isEnabled() ? "1" : "4", user.getUsername(), value(user.getGender()),
            value(user.getNickname()), value(user.getPhone()), value(user.getEmail()), user.getQqNumber(),
            user.getRoles().stream().map(SysRole::getCode).sorted().toList(),
            hierarchyService.canManageUser(operator, user), "system", user.getCreatedAt(), "system",
            user.getUpdatedAt());
    }

    /**
     * 提供当前值。
     *
     * @param value 本次操作接收的值
     * @return 当前值
     */
    private String value(String value) {
        return ObjUtil.isNull(value) ? "" : value;
    }
}
