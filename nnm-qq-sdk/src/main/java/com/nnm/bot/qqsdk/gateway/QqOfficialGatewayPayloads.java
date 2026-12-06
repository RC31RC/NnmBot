package com.nnm.bot.qqsdk.gateway;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.nnm.bot.qqsdk.api.QqOfficialException;
import com.nnm.bot.qqsdk.constant.QqOfficialErrorCode;
import com.nnm.bot.qqsdk.gateway.dto.QqOfficialGatewayPayloadDTO;
import com.nnm.bot.qqsdk.gateway.dto.QqOfficialGatewayPayloadDTO.IdentifyDTO;
import com.nnm.bot.qqsdk.gateway.dto.QqOfficialGatewayPayloadDTO.ResumeDTO;

/** 以固定协议 DTO 构造 Gateway 请求，心跳 d 的 null 和数字保留原协议形状。 */
public final class QqOfficialGatewayPayloads {
    /** 此类型通过静态成员使用，无需创建实例。 */
    private QqOfficialGatewayPayloads() {}

    /**
     * 生成首次建立订阅的 Identify 帧。
     *
     * @param jsonObjectMapper Gateway 协议序列化器
     * @param token 当前应用的访问令牌
     * @param intents 订阅事件的位掩码
     * @param shardIndex 当前分片编号，从 0 开始
     * @param shardCount 分片总数
     * @return 可直接写入 WebSocket 的 JSON 文本
     * @throws QqOfficialException 协议帧无法序列化时
     */
    public static String identify(ObjectMapper jsonObjectMapper, String token, long intents, int shardIndex,
        int shardCount) {
        return serialize(jsonObjectMapper, new QqOfficialGatewayPayloadDTO<>(2,
            new IdentifyDTO("QQBot " + token, intents, new int[] {shardIndex, shardCount})));
    }

    /**
     * 生成恢复订阅及未读事件的 Resume 帧。
     *
     * @param objectMapper Gateway 协议序列化器
     * @param token 当前应用的访问令牌
     * @param sessionId 上一次 READY 返回的会话标识
     * @param sequence 上一个已观察到的事件序号
     * @return 可直接写入 WebSocket 的 JSON 文本
     * @throws QqOfficialException 协议帧无法序列化时
     */
    public static String resume(ObjectMapper objectMapper, String token, String sessionId, int sequence) {
        return serialize(objectMapper,
            new QqOfficialGatewayPayloadDTO<>(6, new ResumeDTO("QQBot " + token, sessionId, sequence)));
    }

    /**
     * 生成携带最近事件序号的心跳。
     *
     * @param objectMapper Gateway 协议序列化器
     * @param sequence 最近已观察到的事件序号，未收到分发时为空
     * @return 可直接写入 WebSocket 的 JSON 文本
     * @throws QqOfficialException 协议帧无法序列化时
     */
    public static String heartbeat(ObjectMapper objectMapper, Integer sequence) {
        return serialize(objectMapper, new QqOfficialGatewayPayloadDTO<>(1, sequence));
    }

    /**
     * 返回{@code serialize}。
     *
     * @param objectMapper JSON 映射器
     * @param qqOfficialGatewayPayload QQ 官方网关载荷
     * @return {@code serialize}文本
     */
    private static String serialize(ObjectMapper objectMapper,
        QqOfficialGatewayPayloadDTO<?> qqOfficialGatewayPayload) {
        try {
            return objectMapper.writeValueAsString(qqOfficialGatewayPayload);
        } catch (JsonProcessingException exception) {
            throw new QqOfficialException(QqOfficialErrorCode.GATEWAY_PAYLOAD_INVALID, exception);
        }
    }
}
