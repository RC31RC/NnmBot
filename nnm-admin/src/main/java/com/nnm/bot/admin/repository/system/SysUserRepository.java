package com.nnm.bot.admin.repository.system;

import com.nnm.bot.admin.pojo.dto.bot.scope.BotScopeAccountDTO;
import com.nnm.bot.admin.pojo.entity.system.SysUser;
import jakarta.persistence.LockModeType;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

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

    /** 登录和刷新共用账号行锁，防止并发签发覆盖同一账号的 Sa-Token 终端列表。 */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select u from SysUser u where lower(u.username) = lower(:username)")
    Optional<SysUser> lockByUsername(String username);

    /**
     * 按QQ 号码查找包含角色。
     *
     * @param qqNumber QQ 号码
     * @return 匹配到的结果，找不到时为空
     */
    @EntityGraph(SysUser.GRAPH_ROLES)
    Optional<SysUser> findWithRolesByQqNumber(String qqNumber);

    /** 按已绑定的 QQ 号一次加载账号、角色和权限。 */
    @EntityGraph(SysUser.GRAPH_AUTHORITIES)
    Optional<SysUser> findWithAuthoritiesByQqNumber(String qqNumber);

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

    /** 删除角色前检查是否仍被分配，无需加载用户和角色集合。 */
    boolean existsByRoles_Id(Long roleId);

    /** 按发现的群成员批量读取已有绑定，未知号码不创建账号。 */
    List<BotScopeAccountDTO> findScopeAccountsByQqNumberIn(Collection<String> qqNumbers);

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

    /** 只投影启用的管理员标识。任务权限可来自其他启用角色，超级管理员无需单独授权。 */
    @Query("""
        select distinct u.id from SysUser u join u.roles adminRole
        where u.enabled = true and adminRole.enabled = true and adminRole.code in ('R_SUPER', 'R_ADMIN')
        and (:permission is null or adminRole.code = 'R_SUPER' or exists (
            select grantRole.id from SysUser recipient join recipient.roles grantRole
            join grantRole.permissions p where recipient.id = u.id and grantRole.enabled = true
            and p.enabled = true and p.code = :permission
        ))
        """)
    List<Long> findNoticeRecipientIds(String permission);
}
