package com.nnm.bot.core.group.repository;

import com.nnm.bot.core.group.domain.BotGroupBot;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

/** 查询和维护逻辑群组到机器人实例的绑定。 */
public interface BotGroupBotRepository extends JpaRepository<BotGroupBot, Long> {

    /**
     * 按群组标识查找机器人业务群机器人，并按平台升序、标识升序排序。
     *
     * @param groupId 群组标识
     * @return 匹配到的机器人业务群机器人列表
     */
    List<BotGroupBot> findAllByGroup_IdOrderByPlatformAscIdAsc(Long groupId);

    /**
     * 按群组标识在集合中与已启用查找机器人业务群机器人。
     *
     * @param groupIds 组标识集合
     * @return 匹配到的机器人业务群机器人列表
     */
    List<BotGroupBot> findAllByGroup_IdInAndEnabledTrue(Collection<Long> groupIds);

    /**
     * 按群组标识与机器人实例标识查找机器人业务群机器人。
     *
     * @param groupId 群组标识
     * @param botInstanceId 机器人实例标识
     * @return 匹配到的结果，找不到时为空
     */
    Optional<BotGroupBot> findByGroup_IdAndBotInstanceId(Long groupId, Long botInstanceId);

    /**
     * 按群组标识与平台检查是否存在机器人业务群机器人。
     *
     * @param groupId 群组标识
     * @param platform 平台
     * @return 检查通过时返回 true
     */
    boolean existsByGroup_IdAndPlatform(Long groupId, String platform);

    /**
     * 按机器人实例标识检查是否存在机器人业务群机器人。
     *
     * @param instanceId 实例标识
     * @return 检查通过时返回 true
     */
    boolean existsByBotInstanceId(Long instanceId);

    /**
     * 按群组标识删除机器人业务群机器人。
     *
     * @param groupId 群组标识
     */
    void deleteAllByGroup_Id(Long groupId);

    /** 群管理列表一次读取所有绑定，保持平台和绑定标识排序。 */
    List<BotGroupBot> findAllByOrderByPlatformAscIdAsc();
}
