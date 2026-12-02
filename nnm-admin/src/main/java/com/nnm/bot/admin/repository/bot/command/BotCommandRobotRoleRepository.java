package com.nnm.bot.admin.repository.bot.command;

import com.nnm.bot.admin.pojo.dto.bot.command.BotCommandInstanceGrantDTO;
import com.nnm.bot.admin.pojo.entity.bot.command.BotCommandRobotRole;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Collection;

/** 查询机器人能力角色可调用的命令授权关系。 */
public interface BotCommandRobotRoleRepository extends JpaRepository<BotCommandRobotRole, Long> {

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

    List<BotCommandRobotRole> findAllByRobotRoleId(Long robotRoleId);

    List<BotCommandRobotRole> findAllByRobotRoleIdIn(Collection<Long> robotRoleIds);

    void deleteAllByCommandId(Long commandId);

    void deleteAllByRobotRoleId(Long robotRoleId);
}
