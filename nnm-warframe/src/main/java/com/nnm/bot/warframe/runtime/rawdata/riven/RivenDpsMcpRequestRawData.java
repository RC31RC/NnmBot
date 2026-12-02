package com.nnm.bot.warframe.runtime.rawdata.riven;

import java.util.Map;

/** WFSim JSON-RPC 工具调用的请求形状。 */
public record RivenDpsMcpRequestRawData(String jsonrpc, int id, String method, ToolRawData params) {
    /** 公开工具名与其输入参数。 */
    public record ToolRawData(String name, Map<String, ?> arguments) {
    }
}
