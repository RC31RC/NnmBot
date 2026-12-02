package com.nnm.bot.qqsdk.gateway.dto;

import com.fasterxml.jackson.annotation.JsonProperty;

/** QQ 官方 Gateway 的 op/d 协议封包。 */
public record QqOfficialGatewayPayloadDTO<T>(int op, T d) {
    /** 首次握手的凭据、事件订阅掩码与分片坐标。 */
    public record IdentifyDTO(String token, long intents, int[] shard) {
    }

    /** 恢复已有会话时提交上次收到的事件序号。 */
    public record ResumeDTO(String token, @JsonProperty("session_id") String sessionId, int seq) {
    }
}
