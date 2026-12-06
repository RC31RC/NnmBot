package com.nnm.bot.admin.repository.system;

import com.nnm.bot.admin.pojo.entity.system.SysUser;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import jakarta.persistence.LockModeType;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

/** 查询后台用户、账号状态及其角色关联。 */
public interface SysUserRepository extends JpaRepository<SysUser, Long> {

    /**
     * 按用户名查找后台用户。
     *
     * @param username 用户名
     * @return 匹配到的结果，找不到时为空
     */
    @EntityGraph(SysUser.GRAPH_AUTHORITIES)
    Optional<SysUser> findByUsername(String username);

    /**
     * 按用户名忽略大小写查找后台用户。
     *
     * @param username 用户名
     * @return 匹配到的结果，找不到时为空
     */
    @EntityGraph(SysUser.GRAPH_AUTHORITIES)
    Optional<SysUser> findByUsernameIgnoreCase(String username);

    /**
     * 按标识查找包含{@code Authorities}。
     *
     * @param id 目标后台用户的标识
     * @return 匹配到的结果，找不到时为空
     */
    @EntityGraph(SysUser.GRAPH_AUTHORITIES)
    Optional<SysUser> findWithAuthoritiesById(Long id);

    /**
     * 按标识查找包含角色。
     *
     * @param id 目标后台用户的标识
     * @return 匹配到的结果，找不到时为空
     */
    @EntityGraph(SysUser.GRAPH_ROLES)
    Optional<SysUser> findWithRolesById(Long id);

    /**
     * 锁定按主键。
     *
     * @param id 目标后台用户的标识
     * @return 匹配到的结果，找不到时为空
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select u from SysUser u where u.id = :id")
    Optional<SysUser> lockById(long id);

    /**
     * 按QQ 号码查找包含角色。
     *
     * @param qqNumber QQ 号码
     * @return 匹配到的结果，找不到时为空
     */
    @EntityGraph(SysUser.GRAPH_ROLES)
    Optional<SysUser> findWithRolesByQqNumber(String qqNumber);

    /**
     * 按标识与已启用检查是否存在后台用户。
     *
     * @param id 目标后台用户的标识
     * @return 检查通过时返回 true
     */
    boolean existsByIdAndEnabledTrue(Long id);

    /**
     * 按用户名忽略大小写检查是否存在后台用户。
     *
     * @param username 用户名
     * @return 检查通过时返回 true
     */
    boolean existsByUsernameIgnoreCase(String username);

    /**
     * 按角色集合标识查找后台用户。
     *
     * @param roleId 角色标识
     * @return 匹配到的后台用户列表
     */
    @EntityGraph(SysUser.GRAPH_ROLES)
    List<SysUser> findAllByRoles_Id(Long roleId);

    /**
     * 按查找后台用户。
     *
     * @param pageable 分页和排序参数
     * @return 带总条目数的当前页结果
     */
    Page<IdOnly> findPageBy(Pageable pageable);

    /**
     * 按用户名{@code Containing}忽略大小写查找后台用户。
     *
     * @param username 用户名
     * @param pageable 分页和排序参数
     * @return 带总条目数的当前页结果
     */
    Page<IdOnly> findPageByUsernameContainingIgnoreCase(String username, Pageable pageable);

    /**
     * 按标识在集合中查找后台用户。
     *
     * @param ids 标识集合
     * @return 匹配到的后台用户列表
     */
    @EntityGraph(SysUser.GRAPH_ROLES)
    List<SysUser> findPageDetailsByIdIn(Collection<Long> ids);

    /**
     * 按标识在集合中查找后台用户。
     *
     * @param ids 标识集合
     * @return 匹配到的后台用户列表
     */
    @EntityGraph(SysUser.GRAPH_ROLES)
    List<SysUser> findAllWithRolesByIdIn(Collection<Long> ids);

    interface IdOnly {

        /**
         * 读取标识。
         *
         * @return 标识
         */
        Long getId();
    }
}
