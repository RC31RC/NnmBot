package com.nnm.bot.admin.service.auth.impl;

import com.nnm.bot.admin.config.properties.AdminBootstrapProperties;
import com.nnm.bot.admin.constant.AdminAuthErrorCode;
import com.nnm.bot.admin.pojo.dto.auth.RbacAuthoritiesDTO;
import com.nnm.bot.admin.pojo.entity.system.SysRole;
import com.nnm.bot.admin.pojo.entity.system.SysUser;
import com.nnm.bot.admin.repository.system.SysRoleRepository;
import com.nnm.bot.admin.repository.system.SysUserRepository;
import com.nnm.bot.admin.service.auth.RbacAccountService;
import com.nnm.bot.common.error.BusinessException;
import jakarta.annotation.Resource;
import java.util.List;
import java.util.Optional;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 在认证边界确认用户账号仍处于启用状态。 */
@Service
public class RbacAccountServiceImpl implements RbacAccountService {

    /** 管理员角色来自已执行的初始化脚本。 */
    @Resource
    private SysRoleRepository sysRoleRepository;
    /** 仅在首次创建管理员时处理初始密码。 */
    @Resource
    private PasswordEncoder passwordEncoder;
    /** 控制本地管理员初始化。 */
    @Resource
    private AdminBootstrapProperties adminBootstrapProperties;

    @Resource
    private SysUserRepository sysUserRepository;

    /**
     * 校验启用。
     *
     * @param userId 后台用户标识
     */
    public void checkEnabled(long userId) {
        if (!sysUserRepository.existsByIdAndEnabledTrue(userId)) {
            throw new BusinessException(AdminAuthErrorCode.ACCOUNT_UNAVAILABLE);
        }
    }

    /** {@inheritDoc} */
    @Override
    public RbacAuthoritiesDTO authorities(long userId) {
        return enabledAuthorities(sysUserRepository.findWithAuthoritiesById(userId));
    }

    /** {@inheritDoc} */
    @Override
    public boolean hasPermissionForBoundQq(String qqNumber, String permission) {
        return qqNumber != null && !qqNumber.isBlank()
            && enabledAuthorities(sysUserRepository.findWithAuthoritiesByQqNumber(qqNumber).filter(SysUser::isEnabled))
                .permissions().contains(permission);
    }

    /** Sa-Token 和已绑定的机器人渠道按同一套角色与权限启用规则计算。 */
    private static RbacAuthoritiesDTO enabledAuthorities(Optional<SysUser> account) {
        List<SysRole> active =
            account.stream().flatMap(user -> user.getRoles().stream()).filter(SysRole::isEnabled).toList();
        return new RbacAuthoritiesDTO(active.stream().map(SysRole::getCode).sorted().toList(),
            active.stream().flatMap(role -> role.getPermissions().stream()).filter(permission -> permission.isEnabled())
                .map(permission -> permission.getCode()).distinct().sorted().toList());
    }

    /** {@inheritDoc} */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public void initializeAdministrator() {
        if (!adminBootstrapProperties.isEnabled()) {
            return;
        }
        adminBootstrapProperties.validateWhenEnabled();

        SysRole superAdmin = sysRoleRepository.findByCode("R_SUPER")
            .orElseThrow(() -> new IllegalStateException("RBAC seed data is missing: execute sql/init.sql first"));

        String username = adminBootstrapProperties.getUsername();
        if (sysUserRepository.findByUsername(username).isPresent()) {
            return;
        }

        SysUser user = new SysUser();
        user.setUsername(username);
        user.setPassword(passwordEncoder.encode(adminBootstrapProperties.getPassword()));
        user.setEnabled(true);
        user.getRoles().add(superAdmin);
        sysUserRepository.save(user);
    }
}
