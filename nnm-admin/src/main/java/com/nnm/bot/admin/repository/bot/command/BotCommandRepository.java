package com.nnm.bot.admin.repository.bot.command;

import com.nnm.bot.admin.pojo.entity.bot.command.BotCommand;
import org.springframework.data.jpa.repository.JpaRepository;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Lock;
import java.util.Optional;

/** 查询管理端维护的机器人命令定义。 */
public interface BotCommandRepository extends JpaRepository<BotCommand, Long> {

    /** 所有实例保存触发词时锁定同一条基础命令，串行校验名称和别名占用，不阻塞普通快照读取。 */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<BotCommand> findFirstByOrderByIdAsc();

    /**
     * 按编码忽略大小写查找机器人命令。
     *
     * @param code 目标机器人命令的编码
     * @return 匹配到的结果，找不到时为空
     */
    Optional<BotCommand> findByCodeIgnoreCase(String code);

}
