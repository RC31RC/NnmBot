package com.nnm.bot.admin.repository.bot.command;

import com.nnm.bot.admin.pojo.entity.bot.command.BotCommandRole;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

/** 查询命令与后台用户角色之间的授权关系。 */
public interface BotCommandRoleRepository extends JpaRepository<BotCommandRole, Long> {

    /**
     * 按命令标识查找机器人命令角色。
     *
     * @param commandId 命令标识
     * @return 匹配到的机器人命令角色列表
     */
    List<BotCommandRole> findAllByCommandId(Long commandId);

    /**
     * 按命令标识删除机器人命令角色。
     *
     * @param commandId 命令标识
     */
    void deleteAllByCommandId(Long commandId);
}
