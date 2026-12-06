package com.nnm.bot.admin.repository.bot.role;

import com.nnm.bot.admin.pojo.entity.bot.role.BotRobotRoleInstance;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;

/** 查询机器人能力角色与具体渠道实例的分配关系。 */
public interface BotRobotRoleInstanceRepository extends JpaRepository<BotRobotRoleInstance, Long> {

    /**
     * 按机器人角色标识查找机器人能力角色实例。
     *
     * @param robotRoleId 机器人角色标识
     * @return 匹配到的机器人能力角色实例列表
     */
    List<BotRobotRoleInstance> findAllByRobotRoleId(Long robotRoleId);

    /**
     * 按机器人角色标识在集合中查找机器人能力角色实例。
     *
     * @param robotRoleIds 机器人角色标识集合
     * @return 匹配到的机器人能力角色实例列表
     */
    List<BotRobotRoleInstance> findAllByRobotRoleIdIn(Collection<Long> robotRoleIds);

    /**
     * 按机器人实例标识查找机器人能力角色实例。
     *
     * @param botInstanceId 机器人实例标识
     * @return 匹配到的机器人能力角色实例列表
     */
    List<BotRobotRoleInstance> findAllByBotInstanceId(Long botInstanceId);

    /** 检查实例是否仍被能力角色使用。 */
    boolean existsByBotInstanceId(Long botInstanceId);

    /**
     * 按机器人角色标识检查是否存在机器人能力角色实例。
     *
     * @param robotRoleId 机器人角色标识
     * @return 检查通过时返回 true
     */
    boolean existsByRobotRoleId(Long robotRoleId);

    /**
     * 按机器人角色标识删除机器人能力角色实例。
     *
     * @param robotRoleId 机器人角色标识
     */
    void deleteAllByRobotRoleId(Long robotRoleId);
}
