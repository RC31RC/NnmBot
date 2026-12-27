package com.nnm.bot.admin.service.auth;

import com.nnm.bot.admin.pojo.dto.auth.RbacAuthoritiesDTO;

/** 提供认证流程使用的账号状态校验。 */
public interface RbacAccountService {

    /**
     * 确认用户账号处于允许登录的状态。
     *
     * @param userId 用户主键
     */
    void checkEnabled(long userId);

    /** 按账号加载授权，未知用户返回空的权限集合。 */
    RbacAuthoritiesDTO authorities(long userId);

    /** 按可信渠道已核实的 QQ 号查询启用账号的权限，未绑定时拒绝。 */
    boolean hasPermissionForBoundQq(String qqNumber, String permission);

    /** 仅在显式启用初始化且账号尚未创建时写入管理员账户。 */
    void initializeAdministrator();
}
