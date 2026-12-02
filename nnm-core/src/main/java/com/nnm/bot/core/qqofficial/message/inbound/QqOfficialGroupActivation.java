package com.nnm.bot.core.qqofficial.message.inbound;

/** QQ 官方入站消息用于登记已授权群组的渠道标识。 */
public interface QqOfficialGroupActivation {

    /**
     * 为已分配给当前 AppID 的逻辑群组登记群 OpenID。
     *
     * @param appId 接收事件的 QQ 官方应用
     * @param qqGroupNumber 消息中声明的真实 QQ 群号
     * @param groupOpenid 平台事件中的群 OpenID
     * @return 发回当前 QQ 群的简短结果
     */
    String activate(String appId, String qqGroupNumber, String groupOpenid);
}
