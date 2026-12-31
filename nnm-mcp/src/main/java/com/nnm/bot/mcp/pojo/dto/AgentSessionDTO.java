package com.nnm.bot.mcp.pojo.dto;

import com.nnm.bot.core.channel.constant.BotPlatform;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.UUID;

/** 仅限已认证的智能体进程提交群消息来源或一次性后台票据。控制指令不进入工具目录。 */
public record AgentSessionDTO(UUID ticket, BotPlatform platform, @Pattern(regexp = "[0-9]{1,32}") String botAccountId,
    @Pattern(regexp = "[A-Za-z0-9_-]{1,160}") String senderId,
    @Pattern(regexp = "[A-Za-z0-9_-]{1,160}") String conversationId, @Size(min = 1, max = 512) String messageId,
    // 原始事件中的发送者角色只在本次任务有效。适配器未提供时禁止推断。
    @Pattern(regexp = "owner|admin|member") String groupRole,
    @Pattern(regexp = "连接后台|断开后台|riven-review( [a-f0-9-]{36})?|确认 [a-f0-9]{16}") String control) {
}
