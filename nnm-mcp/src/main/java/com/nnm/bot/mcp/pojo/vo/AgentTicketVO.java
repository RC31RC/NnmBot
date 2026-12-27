package com.nnm.bot.mcp.pojo.vo;

import java.util.UUID;

/** 供本人 Art Bot 请求使用的一次性凭据，不能直接调用工具。 */
public record AgentTicketVO(UUID ticket, String message) {
}
