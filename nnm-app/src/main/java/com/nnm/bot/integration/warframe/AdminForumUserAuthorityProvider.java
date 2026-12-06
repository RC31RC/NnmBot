package com.nnm.bot.integration.warframe;

import com.nnm.bot.admin.service.system.RbacHierarchyService;
import com.nnm.bot.warframe.persistent.curated.service.forum.ForumUserAuthorityProvider;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Component;

import java.util.Collection;
import java.util.Map;

/**
 * 在应用组装层连接后台 RBAC 与 Warframe 论坛，保持两个业务模块单向独立。
 */
@Component
public class AdminForumUserAuthorityProvider implements ForumUserAuthorityProvider {

    /** 判断论坛操作所需的后台用户角色层级。 */
    @Resource
    private RbacHierarchyService rbacHierarchyService;

    /**
     * @param administratorUserId 后台用户主键
     * @return 用于论坛权限判定的有效角色层级
     */
    @Override
    public int effectiveLevel(long administratorUserId) {
        return rbacHierarchyService.effectiveLevel(administratorUserId);
    }

    /**
     * @param administratorUserIds 待核对角色层级的后台用户主键
     * @return 按用户主键分组的已分配角色层级
     */
    @Override
    public Map<Long, Integer> assignedLevels(Collection<Long> administratorUserIds) {
        return rbacHierarchyService.assignedLevels(administratorUserIds);
    }
}
