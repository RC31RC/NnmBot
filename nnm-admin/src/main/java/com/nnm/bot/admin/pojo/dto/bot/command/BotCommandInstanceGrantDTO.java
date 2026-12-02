package com.nnm.bot.admin.pojo.dto.bot.command;

/** 通过启用的机器人角色被授权执行命令的实例。 */
public record BotCommandInstanceGrantDTO(Long commandId, Long instanceId) {
}
