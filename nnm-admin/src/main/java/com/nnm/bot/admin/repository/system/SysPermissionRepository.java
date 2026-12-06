package com.nnm.bot.admin.repository.system;

import com.nnm.bot.admin.pojo.entity.system.SysPermission;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

/** 查询角色绑定的稳定权限码集合。 */
public interface SysPermissionRepository extends JpaRepository<SysPermission, Long> {

    /**
     * 按编码查找后台权限。
     *
     * @param code 目标后台权限的编码
     * @return 匹配到的结果，找不到时为空
     */
    Optional<SysPermission> findByCode(String code);

    /**
     * 按编码忽略大小写检查是否存在后台权限。
     *
     * @param code 目标后台权限的编码
     * @return 检查通过时返回 true
     */
    boolean existsByCodeIgnoreCase(String code);

    /**
     * 按菜单标识检查是否存在后台权限。
     *
     * @param menuId 菜单标识
     * @return 检查通过时返回 true
     */
    boolean existsByMenuId(Long menuId);

    /**
     * 按菜单标识查找后台权限，并按编码升序排序。
     *
     * @param menuId 菜单标识
     * @return 匹配到的后台权限列表
     */
    List<SysPermission> findAllByMenuIdOrderByCodeAsc(Long menuId);

    /**
     * 查找后台权限，并按编码升序排序。
     *
     * @return 匹配到的后台权限列表
     */
    List<SysPermission> findAllByOrderByCodeAsc();
}
