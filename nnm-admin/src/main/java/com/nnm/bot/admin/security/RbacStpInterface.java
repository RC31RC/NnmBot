package com.nnm.bot.admin.security;

import cn.dev33.satoken.stp.StpInterface;
import com.nnm.bot.admin.pojo.entity.system.SysRole;
import com.nnm.bot.admin.pojo.entity.system.SysUser;
import com.nnm.bot.admin.repository.system.SysUserRepository;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Component;

import java.util.List;

/** 将 Sa-Token 权限查询委托给 RBAC 服务。 */
/** 将 Sa-Token 权限查询委托给 RBAC 服务。 */
@Component
public class RbacStpInterface implements StpInterface {

    @Resource
    private SysUserRepository userRepository;

    /**
     * 获取权限列表。
     *
     * @param loginId 登录标识
     * @param loginType 登录类型
     * @return 匹配到的字符串列表
     */
    @Override
    public List<String> getPermissionList(Object loginId, String loginType) {
        return user(loginId).getRoles().stream().filter(SysRole::isEnabled)
            .flatMap(role -> role.getPermissions().stream()).filter(permission -> permission.isEnabled())
            .map(permission -> permission.getCode()).distinct().sorted().toList();
    }

    /**
     * 获取角色列表。
     *
     * @param loginId 登录标识
     * @param loginType 登录类型
     * @return 匹配到的字符串列表
     */
    @Override
    public List<String> getRoleList(Object loginId, String loginType) {
        return user(loginId).getRoles().stream().filter(SysRole::isEnabled).map(SysRole::getCode).sorted().toList();
    }

    /**
     * 返回用户。
     *
     * @param loginId 登录标识
     * @return 后台用户
     */
    private SysUser user(Object loginId) {
        long userId;
        try {
            userId = Long.parseLong(String.valueOf(loginId));
        } catch (NumberFormatException e) {
            return new SysUser();
        }
        return userRepository.findWithAuthoritiesById(userId).orElseGet(SysUser::new);
    }
}
