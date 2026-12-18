package com.nnm.bot.admin.repository.system;

import com.nnm.bot.admin.pojo.entity.system.SysRole;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

/** 查询后台角色及其菜单、权限关联。 */
public interface SysRoleRepository extends JpaRepository<SysRole, Long> {

    /**
     * 按编码查找后台角色。
     *
     * @param code 目标后台角色的编码
     * @return 匹配到的结果，找不到时为空
     */
    Optional<SysRole> findByCode(String code);

    /**
     * 按标识查找包含授权项。
     *
     * @param id 目标后台角色的标识
     * @return 匹配到的结果，找不到时为空
     */
    @EntityGraph(attributePaths = {"menus", "permissions"})
    Optional<SysRole> findWithGrantsById(Long id);

    /**
     * 按编码忽略大小写检查是否存在后台角色。
     *
     * @param code 目标后台角色的编码
     * @return 检查通过时返回 true
     */
    boolean existsByCodeIgnoreCase(String code);

    /**
     * 按名称{@code Containing}忽略大小写或编码{@code Containing}忽略大小写查找后台角色。
     *
     * @param name 目标后台角色的名称
     * @param code 目标后台角色的编码
     * @param pageable 分页和排序参数
     * @return 带总条目数的当前页结果
     */
    Page<SysRole> findByNameContainingIgnoreCaseOrCodeContainingIgnoreCase(String name, String code, Pageable pageable);

    /** 仅加载待分配的角色，未知编码由业务层统一校验。 */
    List<SysRole> findAllByCodeIn(Collection<String> codes);

    /** 删除菜单前一次加载实际关联的角色与授权集合。 */
    @EntityGraph(attributePaths = "menus")
    List<SysRole> findAllByMenus_Id(Long menuId);

    /** 删除权限前一次加载实际关联的角色与授权集合。 */
    @EntityGraph(attributePaths = "permissions")
    List<SysRole> findAllByPermissions_Id(Long permissionId);
}
