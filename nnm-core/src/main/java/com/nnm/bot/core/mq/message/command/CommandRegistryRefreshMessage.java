package com.nnm.bot.core.mq.message.command;

import com.nnm.bot.core.mq.messagedescriptor.command.CommandRegistryRefreshMessageDescriptor;
import java.util.UUID;

/** 命令配置提交后发出的失效标识；配置正文以数据库为准。 */
public final class CommandRegistryRefreshMessage extends CommandRegistryRefreshMessageDescriptor {
    /** 初始化命令注册表刷新消息持有的状态与依赖。 */
    public CommandRegistryRefreshMessage() {}

    /** @param changeId 已提交变更的唯一标识 */
    public CommandRegistryRefreshMessage(UUID changeId) {
        super(changeId);
    }
}
