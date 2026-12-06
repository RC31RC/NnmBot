package com.nnm.bot.qqsdk.constant;

/** 当前接入的 QQ 频道与单聊消息事件补充名称。 */
public final class QqOfficialGatewayEvents {
    public static final String C2C_MESSAGE_CREATE = "C2C_MESSAGE_CREATE";
    public static final String GROUP_AT_MESSAGE_CREATE = "GROUP_AT_MESSAGE_CREATE";
    public static final String GROUP_MESSAGE_CREATE = "GROUP_MESSAGE_CREATE";
    public static final String AT_MESSAGE_CREATE = "AT_MESSAGE_CREATE";
    public static final String DIRECT_MESSAGE_CREATE = "DIRECT_MESSAGE_CREATE";

    /** 此类型通过静态成员使用，无需创建实例。 */
    private QqOfficialGatewayEvents() {}
}
