package com.nnm.bot.qqsdk.constant;

import com.nnm.bot.qqsdk.gateway.dto.QqOfficialEventPayloadDTO;
import com.nnm.bot.qqsdk.gateway.dto.QqOfficialGatewayEventDTO;
import com.nnm.bot.qqsdk.gateway.dto.QqOfficialGroupMemberEventDTO;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.Map;
import com.nnm.bot.qqsdk.constant.QqOfficialGatewayEventType;

/** QQ 官方文档当前列出的 Gateway 分发事件。 */
public enum QqOfficialGatewayEventType {
    INTERACTION_CREATE(1L << 26, QqOfficialEventPayloadDTO.InteractionDTO.class),
    SUBSCRIBE_MESSAGE_STATUS(1L << 25, QqOfficialEventPayloadDTO.SubscriptionDTO.class),
    FRIEND_ADD(1L << 25, QqOfficialEventPayloadDTO.FriendDTO.class),
    FRIEND_DEL(1L << 25, QqOfficialEventPayloadDTO.FriendDTO.class),
    C2C_MESSAGE_CREATE(1L << 25, QqOfficialGatewayEventDTO.class),
    C2C_MSG_RECEIVE(1L << 25, QqOfficialEventPayloadDTO.FriendDTO.class),
    C2C_MSG_REJECT(1L << 25, QqOfficialEventPayloadDTO.FriendDTO.class),
    GROUP_ADD_ROBOT(1L << 25, QqOfficialEventPayloadDTO.GroupLifecycleDTO.class),
    GROUP_DEL_ROBOT(1L << 25, QqOfficialEventPayloadDTO.GroupLifecycleDTO.class),
    GROUP_JOIN_REQUEST(1L << 24, QqOfficialEventPayloadDTO.GroupJoinRequestDTO.class),
    GROUP_MSG_RECEIVE(1L << 25, QqOfficialEventPayloadDTO.GroupLifecycleDTO.class),
    GROUP_MSG_REJECT(1L << 25, QqOfficialEventPayloadDTO.GroupLifecycleDTO.class),
    GROUP_AT_MESSAGE_CREATE(1L << 25, QqOfficialGatewayEventDTO.class),
    GROUP_MESSAGE_CREATE(1L << 25, QqOfficialGatewayEventDTO.class),
    GROUP_MEMBER_ADD(1L << 24, QqOfficialGroupMemberEventDTO.class),
    GROUP_MEMBER_REMOVE(1L << 24, QqOfficialGroupMemberEventDTO.class),
    GUILD_CREATE(1L << 0, QqOfficialEventPayloadDTO.GuildLifecycleDTO.class),
    GUILD_UPDATE(1L << 0, QqOfficialEventPayloadDTO.GuildLifecycleDTO.class),
    GUILD_DELETE(1L << 0, QqOfficialEventPayloadDTO.GuildLifecycleDTO.class),
    CHANNEL_CREATE(1L << 0, QqOfficialEventPayloadDTO.ChannelLifecycleDTO.class),
    CHANNEL_UPDATE(1L << 0, QqOfficialEventPayloadDTO.ChannelLifecycleDTO.class),
    CHANNEL_DELETE(1L << 0, QqOfficialEventPayloadDTO.ChannelLifecycleDTO.class);

    private static final Map<String, QqOfficialGatewayEventType> BY_WIRE_NAME;

    static {
        Map<String, QqOfficialGatewayEventType> names = new LinkedHashMap<>();
        for (QqOfficialGatewayEventType event : values()) {
            names.put(event.name(), event);
        }
        BY_WIRE_NAME = Map.copyOf(names);
    }

    private final long intent;
    private final Class<?> payloadType;

    /**
     * 初始化QQ 官方网关事件类型持有的状态与依赖。
     *
     * @param intent {@code intent}
     * @param payloadType 载荷类型
     */
    QqOfficialGatewayEventType(long intent, Class<?> payloadType) {
        this.intent = intent;
        this.payloadType = payloadType;
    }

    /**
     * 提供订阅该网关事件需要声明的 intent 位。
     *
     * @return 订阅该网关事件需要声明的 intent 位
     */
    public long intent() {
        return intent;
    }

    /**
     * 返回载荷类型。
     *
     * @return {@code Class}
     */
    public Class<?> payloadType() {
        return payloadType;
    }

    /** 查询已记录的事件类型。未知事件仍由 Gateway 交给监听器。 */
    public static QqOfficialGatewayEventType fromWireName(String value) {
        return value == null ? null : BY_WIRE_NAME.get(value);
    }

    /** 合并正式事件需要的 Intent 位，用于建立 Gateway 会话。 */
    public static long intents(EnumSet<QqOfficialGatewayEventType> events) {
        long mask = 0;
        for (QqOfficialGatewayEventType event : events) {
            mask |= event.intent;
        }
        return mask;
    }
}
