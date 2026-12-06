package com.nnm.bot.admin.repository.system;

import com.nnm.bot.admin.pojo.entity.system.SysMenu;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

/** 查询后台导航菜单及角色可见菜单。 */
public interface SysMenuRepository extends JpaRepository<SysMenu, Long> {

    /**
     * 按名称查找后台菜单。
     *
     * @param name 目标后台菜单的名称
     * @return 匹配到的结果，找不到时为空
     */
    Optional<SysMenu> findByName(String name);

    /**
     * 按名称忽略大小写检查是否存在后台菜单。
     *
     * @param name 目标后台菜单的名称
     * @return 检查通过时返回 true
     */
    boolean existsByNameIgnoreCase(String name);

    /**
     * 按父级标识检查是否存在后台菜单。
     *
     * @param parentId 父级标识
     * @return 检查通过时返回 true
     */
    boolean existsByParentId(Long parentId);

    /**
     * 查找后台菜单，并按排序位置升序、标识升序排序。
     *
     * @return 匹配到的后台菜单列表
     */
    List<SysMenu> findAllByOrderBySortOrderAscIdAsc();

    /**
     * 按已启用查找后台菜单，并按排序位置升序、标识升序排序。
     *
     * @return 匹配到的后台菜单列表
     */
    List<SysMenu> findAllByEnabledTrueOrderBySortOrderAscIdAsc();
}
