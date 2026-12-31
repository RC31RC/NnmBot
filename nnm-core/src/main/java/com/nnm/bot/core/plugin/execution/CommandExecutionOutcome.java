package com.nnm.bot.core.plugin.execution;

import com.nnm.bot.core.plugin.api.CommandResult;
import com.nnm.bot.core.plugin.registry.RuntimeCommand;

/** 事务结束后可交付的业务结果或交互回执，不携带事务、锁作用域或 JPA 实体。 */
public record CommandExecutionOutcome(RuntimeCommand command, CommandResult result) {
}
