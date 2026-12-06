package com.nnm.bot.admin.repository.bot.command;

import com.nnm.bot.admin.pojo.entity.bot.command.BotCommandAlias;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/** 查询并维护命令主名称与附加触发词。 */
public interface BotCommandAliasRepository extends JpaRepository<BotCommandAlias, Long> {

    /**
     * 按命令标识查找机器人命令别名。
     *
     * @param commandId 命令标识
     * @return 匹配到的机器人命令别名列表
     */
    List<BotCommandAlias> findAllByCommandId(Long commandId);

    /**
     * 按命令标识删除机器人命令别名。
     *
     * @param commandId 命令标识
     * @return {@code delete}全部按命令标识
     */
    @Modifying
    @Transactional
    @Query("delete from BotCommandAlias alias where alias.commandId = :commandId")
    int deleteAllByCommandId(Long commandId);
}
