package com.nnm.bot.admin.security;

import cn.dev33.satoken.stp.StpInterface;
import com.nnm.bot.admin.pojo.dto.auth.RbacAuthoritiesDTO;
import com.nnm.bot.admin.service.auth.RbacAccountService;
import jakarta.annotation.Resource;
import java.util.List;
import org.springframework.stereotype.Component;

/** 将 Sa-Token 权限查询委托给账户服务。 */
@Component
public class RbacStpInterface implements StpInterface {
    /** 授权信息由后台账号和角色统一解析。 */
    @Resource
    private RbacAccountService rbacAccountService;

    /** {@inheritDoc} */
    @Override
    public List<String> getPermissionList(Object loginId, String loginType) {
        return authorities(loginId).permissions();
    }

    /** {@inheritDoc} */
    @Override
    public List<String> getRoleList(Object loginId, String loginType) {
        return authorities(loginId).roles();
    }

    /** 无效的协议身份没有后台权限。 */
    private RbacAuthoritiesDTO authorities(Object loginId) {
        long userId;
        try {
            userId = Long.parseLong(String.valueOf(loginId));
        } catch (NumberFormatException exception) {
            return new RbacAuthoritiesDTO(List.of(), List.of());
        }
        return rbacAccountService.authorities(userId);
    }
}
