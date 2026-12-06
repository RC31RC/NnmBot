package com.nnm.bot.admin.controller.assembler;

import com.nnm.bot.admin.pojo.dto.system.AuthDTO;
import com.nnm.bot.admin.pojo.dto.system.MenuDTO;
import com.nnm.bot.admin.pojo.dto.system.MenuMetaDTO;
import com.nnm.bot.admin.pojo.dto.system.OperationLogDTO;
import com.nnm.bot.admin.pojo.dto.system.PermissionDTO;
import com.nnm.bot.admin.pojo.dto.system.RoleGrantDTO;
import com.nnm.bot.admin.pojo.dto.system.RoleListDTO;
import com.nnm.bot.admin.pojo.dto.system.SessionDTO;
import com.nnm.bot.admin.pojo.dto.system.UserListDTO;
import com.nnm.bot.admin.pojo.vo.system.AuthVO;
import com.nnm.bot.admin.pojo.vo.system.MenuMetaVO;
import com.nnm.bot.admin.pojo.vo.system.MenuVO;
import com.nnm.bot.admin.pojo.vo.system.OperationLogVO;
import com.nnm.bot.admin.pojo.vo.system.PermissionVO;
import com.nnm.bot.admin.pojo.vo.system.RoleGrantVO;
import com.nnm.bot.admin.pojo.vo.system.RoleListVO;
import com.nnm.bot.admin.pojo.vo.system.SessionVO;
import com.nnm.bot.admin.pojo.vo.system.UserListVO;
import com.nnm.bot.common.response.PageResult;
import java.util.List;

/** 在 HTTP 展示边界转换数据，保持服务传输合同独立。 */
public final class AdminSystemViewAssembler {
    /** 此类型通过静态成员使用，无需创建实例。 */
    private AdminSystemViewAssembler() {}

    /**
     * 将当前数据转换为认证VO。
     *
     * @param value 待转换的认证数据
     * @return 匹配或构造出的结果，无法取得时返回 null
     */
    public static AuthVO toAuthVO(AuthDTO value) {
        if (value == null)
            return null;
        return new AuthVO(value.id(), value.title(), value.authMark(), value.enabled());
    }

    /**
     * 将当前数据转换为菜单VO。
     *
     * @param value 待转换的菜单数据
     * @return 匹配或构造出的结果，无法取得时返回 null
     */
    public static MenuVO toMenuVO(MenuDTO value) {
        if (value == null)
            return null;
        return new MenuVO(value.id(), value.parentId(), value.path(), value.name(), value.component(),
            AdminSystemViewAssembler.toMenuMetaVO(value.meta()), value.children() == null ? null
                : value.children().stream().map(AdminSystemViewAssembler::toMenuVO).toList());
    }

    /**
     * 将当前数据转换为菜单VO。
     *
     * @param values 值集合
     * @return 匹配到的菜单VO列表
     */
    public static List<MenuVO> toMenuVO(List<MenuDTO> values) {
        return values.stream().map(AdminSystemViewAssembler::toMenuVO).toList();
    }

    /**
     * 将当前数据转换为菜单{@code Meta}VO。
     *
     * @param menuMeta 菜单{@code Meta}
     * @return 匹配或构造出的结果，无法取得时返回 null
     */
    public static MenuMetaVO toMenuMetaVO(MenuMetaDTO menuMeta) {
        if (menuMeta == null)
            return null;
        return new MenuMetaVO(menuMeta.title(), menuMeta.icon(), menuMeta.keepAlive(), menuMeta.fixedTab(),
            menuMeta.isHideTab(), menuMeta.isFullPage(), menuMeta.isIframe(), menuMeta.link(), menuMeta.activePath(),
            menuMeta.showTextBadge(), menuMeta.sort(), menuMeta.isEnable(), menuMeta.isHide(),
            menuMeta.authList() == null ? null
                : menuMeta.authList().stream().map(AdminSystemViewAssembler::toAuthVO).toList());
    }

    /**
     * 将当前数据转换为操作日志VO。
     *
     * @param operationLog 操作日志
     * @return 匹配或构造出的结果，无法取得时返回 null
     */
    public static OperationLogVO toOperationLogVO(OperationLogDTO operationLog) {
        if (operationLog == null)
            return null;
        return new OperationLogVO(operationLog.id(), operationLog.operatorId(), operationLog.operatorName(),
            operationLog.action(), operationLog.targetType(), operationLog.targetId(), operationLog.detail(),
            operationLog.ipAddress(), operationLog.createdAt());
    }

    /**
     * 将当前数据转换为操作日志VO。
     *
     * @param values 值集合
     * @return 匹配到的操作日志VO列表
     */
    public static List<OperationLogVO> toOperationLogVO(List<OperationLogDTO> values) {
        return values.stream().map(AdminSystemViewAssembler::toOperationLogVO).toList();
    }

    /**
     * 将当前数据转换为操作日志VO。
     *
     * @param page 页面
     * @return 带总条目数的当前页结果
     */
    public static PageResult<OperationLogVO> toOperationLogVO(PageResult<OperationLogDTO> page) {
        return PageResult.of(toOperationLogVO(page.records()), page.current(), page.size(), page.total());
    }

    /**
     * 将当前数据转换为权限VO。
     *
     * @param permission 权限
     * @return 匹配或构造出的结果，无法取得时返回 null
     */
    public static PermissionVO toPermissionVO(PermissionDTO permission) {
        if (permission == null)
            return null;
        return new PermissionVO(permission.id(), permission.code(), permission.name(), permission.type(),
            permission.enabled());
    }

    /**
     * 将当前数据转换为权限VO。
     *
     * @param values 值集合
     * @return 匹配到的权限VO列表
     */
    public static List<PermissionVO> toPermissionVO(List<PermissionDTO> values) {
        return values.stream().map(AdminSystemViewAssembler::toPermissionVO).toList();
    }

    /**
     * 将当前数据转换为角色授权VO。
     *
     * @param roleGrant 角色授权
     * @return 匹配或构造出的结果，无法取得时返回 null
     */
    public static RoleGrantVO toRoleGrantVO(RoleGrantDTO roleGrant) {
        if (roleGrant == null)
            return null;
        return new RoleGrantVO(
            roleGrant.menuTree() == null ? null
                : roleGrant.menuTree().stream().map(AdminSystemViewAssembler::toMenuVO).toList(),
            roleGrant.menuIds(), roleGrant.permissionIds());
    }

    /**
     * 将当前数据转换为角色列表VO。
     *
     * @param roleList 角色列表
     * @return 匹配或构造出的结果，无法取得时返回 null
     */
    public static RoleListVO toRoleListVO(RoleListDTO roleList) {
        if (roleList == null)
            return null;
        return new RoleListVO(roleList.roleId(), roleList.roleName(), roleList.roleCode(), roleList.description(),
            roleList.enabled(), roleList.dataScope(), roleList.authorityLevel(), roleList.manageable(),
            roleList.assignable(), roleList.createTime());
    }

    /**
     * 将当前数据转换为角色列表VO。
     *
     * @param values 值集合
     * @return 匹配到的角色列表VO列表
     */
    public static List<RoleListVO> toRoleListVO(List<RoleListDTO> values) {
        return values.stream().map(AdminSystemViewAssembler::toRoleListVO).toList();
    }

    /**
     * 将当前数据转换为角色列表VO。
     *
     * @param page 页面
     * @return 带总条目数的当前页结果
     */
    public static PageResult<RoleListVO> toRoleListVO(PageResult<RoleListDTO> page) {
        return PageResult.of(toRoleListVO(page.records()), page.current(), page.size(), page.total());
    }

    /**
     * 将当前数据转换为会话VO。
     *
     * @param value 待转换的会话数据
     * @return 匹配或构造出的结果，无法取得时返回 null
     */
    public static SessionVO toSessionVO(SessionDTO value) {
        if (value == null)
            return null;
        return new SessionVO(value.token(), value.userId(), value.userName(), value.deviceType(), value.loginTime(),
            value.timeout());
    }

    /**
     * 将当前数据转换为会话VO。
     *
     * @param values 值集合
     * @return 匹配到的会话VO列表
     */
    public static List<SessionVO> toSessionVO(List<SessionDTO> values) {
        return values.stream().map(AdminSystemViewAssembler::toSessionVO).toList();
    }

    /**
     * 将当前数据转换为用户列表VO。
     *
     * @param userList 用户列表
     * @return 匹配或构造出的结果，无法取得时返回 null
     */
    public static UserListVO toUserListVO(UserListDTO userList) {
        if (userList == null)
            return null;
        return new UserListVO(userList.id(), userList.status(), userList.userName(), userList.userGender(),
            userList.nickName(), userList.userPhone(), userList.userEmail(), userList.qqNumber(), userList.userRoles(),
            userList.manageable(), userList.createBy(), userList.createTime(), userList.updateBy(),
            userList.updateTime());
    }

    /**
     * 将当前数据转换为用户列表VO。
     *
     * @param values 值集合
     * @return 匹配到的用户列表VO列表
     */
    public static List<UserListVO> toUserListVO(List<UserListDTO> values) {
        return values.stream().map(AdminSystemViewAssembler::toUserListVO).toList();
    }

    /**
     * 将当前数据转换为用户列表VO。
     *
     * @param page 页面
     * @return 带总条目数的当前页结果
     */
    public static PageResult<UserListVO> toUserListVO(PageResult<UserListDTO> page) {
        return PageResult.of(toUserListVO(page.records()), page.current(), page.size(), page.total());
    }
}
