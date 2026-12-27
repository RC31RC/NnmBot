package com.nnm.bot.warframe.runtime.service.worldstate;

import com.nnm.bot.core.messaging.model.BotMessageContext;
import com.nnm.bot.warframe.runtime.pojo.dto.worldstate.RotationProposalDTO;
import java.util.Optional;

/** 轮换补录的两阶段确认，普通机器人和 MCP 使用同一个授权后的命令。 */
public interface WarframeRotationEntryService {
    /** 暂存已核验的候选，返回本人一次性确认码，不保存原图和原文。 */
    String stage(BotMessageContext context, String commandCode, RotationProposalDTO<?> proposal);

    /** MCP 确认消息没有命令名，按申请路由，实际执行仍须复核本人及命令权限。 */
    Optional<String> pendingCommand(String key);

    /** 校验来源、命令和成员后消费申请，重新核对轮次并补缺，返回已确认内容。 */
    String confirm(BotMessageContext context, String commandCode, String key);
}
