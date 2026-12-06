package com.nnm.bot.admin.repository.bot.command;

import com.nnm.bot.admin.pojo.dto.bot.command.BotCommandInstanceGrantDTO;
import com.nnm.bot.admin.pojo.entity.bot.command.BotCommandRobotRole;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Collection;

/** 查询机器人能力角色可调用的命令授权关系。 */
public interface BotCommandRobotRoleRepository extends JpaRepository<BotCommandRobotRole, Long> {

    /**
     * 按命令标识查找机器人命令机器人角色。
     *
     * @param commandId 命令标识
     * @return 匹配到的机器人命令机器人角色列表
     */
    List<BotCommandRobotRole> findAllByCommandId(Long commandId);

    /**
     * 批量读取启用的机器人角色授予的命令能力。
     *
     * @return 已去重的命令与实例主键组合
     */
    @Query("""
        select distinct new com.nnm.bot.admin.pojo.dto.bot.command.BotCommandInstanceGrantDTO(
            binding.commandId, assignment.botInstanceId)
        from BotCommandRobotRole binding
        join BotRobotRole role on role.id = binding.robotRoleId
        join BotRobotRoleInstance assignment on assignment.robotRoleId = role.id
        where role.enabled = true
        """)
    List<BotCommandInstanceGrantDTO> findEnabledInstanceGrants();

    /**
     * 按机器人角色标识查找机器人命令机器人角色。
     *
     * @param robotRoleId 机器人角色标识
     * @return 匹配到的机器人命令机器人角色列表
     */
    List<BotCommandRobotRole> findAllByRobotRoleId(Long robotRoleId);

    /**
     * 按机器人角色标识在集合中查找机器人命令机器人角色。
     *
     * @param robotRoleIds 机器人角色标识集合
     * @return 匹配到的机器人命令机器人角色列表
     */
    List<BotCommandRobotRole> findAllByRobotRoleIdIn(Collection<Long> robotRoleIds);

    /**
     * 按命令标识删除机器人命令机器人角色。
     *
     * @param commandId 命令标识
     */
    void deleteAllByCommandId(Long commandId);

    /**
     * 按机器人角色标识删除机器人命令机器人角色。
     *
     * @param robotRoleId 机器人角色标识
     */
    void deleteAllByRobotRoleId(Long robotRoleId);
}
