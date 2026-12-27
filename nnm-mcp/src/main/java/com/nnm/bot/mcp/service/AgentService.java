package com.nnm.bot.mcp.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.nnm.bot.mcp.pojo.dto.AgentSessionDTO;
import com.nnm.bot.mcp.pojo.vo.AgentTicketVO;
import java.util.List;
import java.util.Map;

/** MCP 的身份委托和命令执行边界。 */
public interface AgentService {
    /** 为当前登录用户签发一次性委托。 */
    AgentTicketVO issueTicket(long userId);

    /** 认领一条群消息或消费后台票据，返回工具会话或控制操作的最终结果。 */
    JsonNode openSession(AgentSessionDTO agentSessionDTO);

    /** 仅返回当前委托可使用的工具定义，目录查询不产生业务回执。 */
    List<Map<String, Object>> listTools(String token);

    /** 执行活动轮次的一次工具请求，返回 MCP 结果。 */
    JsonNode invoke(String token, String callId, String name, JsonNode arguments);

    /** 是否属于当前实例未过期的轮次。 */
    boolean active(String token);

    /** 智能体完成本轮调用后释放回执和授权。 */
    void closeSession(String token);
}
