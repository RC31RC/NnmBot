package com.nnm.bot.admin.bootstrap;

import com.nnm.bot.admin.service.auth.RbacAccountService;
import jakarta.annotation.Resource;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

/**
 * 仅在明确启用时创建第一个管理员账户。 RBAC 菜单、权限和角色由数据库初始化 SQL 维护。
 */
@Component
public class RbacDataInitializer implements ApplicationRunner {

    /** 初始化判断与写入共享账户服务的事务边界。 */
    @Resource
    private RbacAccountService rbacAccountService;

    /** 在服务启动时检查初始管理员。 */
    @Override
    public void run(ApplicationArguments args) {
        rbacAccountService.initializeAdministrator();
    }
}
