package com.nnm.bot.qqsdk.gateway;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.nnm.bot.qqsdk.constant.QqOfficialGatewayEventType;
import com.nnm.bot.qqsdk.gateway.dto.QqOfficialGatewayEventDTO;
import com.nnm.bot.qqsdk.gateway.dto.QqOfficialGatewayFrameDTO;
import com.nnm.bot.qqsdk.gateway.dto.QqOfficialGroupMemberEventDTO;

/** QQ Gateway 帧和各类分发事件的解码边界。 */
public final class QqOfficialGatewayCodec {
    /** 此类型通过静态成员使用，无需创建实例。 */
    private QqOfficialGatewayCodec() {}

    /** 解析 Gateway 帧，保留待分发的原始 d 值。 */
    public static QqOfficialGatewayFrameDTO frame(ObjectMapper jsonObjectMapper, String payload)
        throws JsonProcessingException {
        return jsonObjectMapper.readValue(payload, QqOfficialGatewayFrameDTO.class);
    }

    /** 解码消息、HELLO 或 READY 载荷。 */
    public static QqOfficialGatewayEventDTO event(ObjectMapper objectMapper, Object data) {
        return objectMapper.convertValue(data, QqOfficialGatewayEventDTO.class);
    }

    /**
     * 按官方事件名解码载荷。保留未知事件的原始载荷，便于接入新出现的官方能力。
     *
     * @param objectMapper JSON 映射器
     * @param name Gateway 事件名称
     * @param data 原始事件数据
     * @return 已知事件的 DTO 或未知事件的原始数据
     */
    public static Object decode(ObjectMapper objectMapper, String name, Object data) {
        QqOfficialGatewayEventType event = QqOfficialGatewayEventType.fromWireName(name);
        return event == null ? data : objectMapper.convertValue(data, event.payloadType());
    }

    /** 解码群成员进出事件，时间戳使用 Unix 秒。 */
    public static QqOfficialGroupMemberEventDTO groupMember(ObjectMapper objectMapper, Object data) {
        return objectMapper.convertValue(data, QqOfficialGroupMemberEventDTO.class);
    }
}
