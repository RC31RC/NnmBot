package com.nnm.bot.warframe.runtime.client.riven;

import com.nnm.bot.warframe.runtime.rawdata.riven.RivenDpsMcpRequestRawData;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.service.annotation.HttpExchange;
import org.springframework.web.service.annotation.PostExchange;

/** WFSim 无状态只读 MCP 调用。 */
@HttpExchange(accept = {"application/json", "text/event-stream"}, contentType = "application/json")
public interface WarframeRivenDpsHttpExchange {
    /**
     * 读取一个 WFSim 工具的 JSON 或 SSE 响应。
     *
     * @param request 已构造的 JSON-RPC 请求
     * @return 协议响应
     */
    @PostExchange("/mcp")
    ResponseEntity<String> call(@RequestBody RivenDpsMcpRequestRawData request);
}
