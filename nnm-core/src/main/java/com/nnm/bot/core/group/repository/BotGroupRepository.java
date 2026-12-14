package com.nnm.bot.core.group.repository;

import com.nnm.bot.core.group.domain.BotGroup;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Optional;

/** 查询群组并为拓扑变更提供串行写锁。 */
public interface BotGroupRepository extends JpaRepository<BotGroup, Long> {

    // 群组拓扑写入串行保护至事务提交，覆盖不同群组之间的变更。
    /**
     * 锁定拓扑。
     *
     * @return 匹配到的机器人业务群列表
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select g from BotGroup g order by g.id")
    List<BotGroup> lockTopology();

    /** 同群的身份创建、绑定与名单同步在同一事务内串行。 */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select g from BotGroup g where g.id = :groupId")
    Optional<BotGroup> lockMemberIdentities(Long groupId);

    /**
     * 查找机器人业务群，并按名称升序、标识升序排序。
     *
     * @return 匹配到的机器人业务群列表
     */
    List<BotGroup> findAllByOrderByNameAscIdAsc();

    /** 检查是否有逻辑群组配置了指定图片主题。 */
    boolean existsByTemplateThemeId(long themeId);

    /**
     * 按OneBot群组标识查找机器人业务群。
     *
     * @param oneBotGroupId OneBot群组标识
     * @return 匹配到的结果，找不到时为空
     */
    Optional<BotGroup> findByOneBotGroupId(String oneBotGroupId);

    /** 按群号先查主键，之后加行锁时重新读取群组配置。 */
    @Query("select g.id from BotGroup g where g.oneBotGroupId = :oneBotGroupId")
    Optional<Long> findIdByOneBotGroupId(String oneBotGroupId);

    /**
     * 按QQ 官方机器人实例标识与QQ 官方组OpenID查找机器人业务群。
     *
     * @param instanceId 实例标识
     * @param openid OpenID
     * @return 匹配到的结果，找不到时为空
     */
    Optional<BotGroup> findByQqOfficialBotInstanceIdAndQqOfficialGroupOpenid(Long instanceId, String openid);

    /**
     * 按QQ 官方机器人实例标识检查是否存在机器人业务群。
     *
     * @param instanceId 实例标识
     * @return 检查通过时返回 true
     */
    boolean existsByQqOfficialBotInstanceId(Long instanceId);
}
