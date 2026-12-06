package com.nnm.bot.admin.controller.assembler.bot;

import com.nnm.bot.admin.pojo.dto.bot.channel.BotChannelInstanceDTO;
import com.nnm.bot.admin.pojo.dto.bot.channel.OneBotAccountProbeDTO;
import com.nnm.bot.admin.pojo.vo.bot.channel.BotChannelInstanceVO;
import com.nnm.bot.admin.pojo.vo.bot.channel.OneBotAccountProbeVO;
import java.util.List;

/** 在 HTTP 展示边界转换数据，保持服务传输合同独立。 */
public final class AdminBotChannelViewAssembler {
    /** 此类型通过静态成员使用，无需创建实例。 */
    private AdminBotChannelViewAssembler() {}

    /**
     * 将当前数据转换为机器人渠道实例VO。
     *
     * @param botChannelInstance 机器人渠道实例
     * @return 匹配或构造出的结果，无法取得时返回 null
     */
    public static BotChannelInstanceVO toBotChannelInstanceVO(BotChannelInstanceDTO botChannelInstance) {
        if (botChannelInstance == null)
            return null;
        return new BotChannelInstanceVO(botChannelInstance.id(), botChannelInstance.platform(),
            botChannelInstance.instanceId(), botChannelInstance.displayName(), botChannelInstance.botAccountId(),
            botChannelInstance.enabled(), botChannelInstance.connectionUrl(),
            botChannelInstance.accessTokenConfigured(), botChannelInstance.reconnectIntervalSeconds(),
            botChannelInstance.appId(), botChannelInstance.clientSecretConfigured(), botChannelInstance.tokenUrl(),
            botChannelInstance.apiBaseUrl(), botChannelInstance.gatewayUrl(), botChannelInstance.intents(),
            botChannelInstance.gatewayConnectTimeoutSeconds(), botChannelInstance.reconnectDelaySeconds(),
            botChannelInstance.runtimeStatus(), botChannelInstance.statusChangedAt(), botChannelInstance.lastError(),
            botChannelInstance.createdAt(), botChannelInstance.updatedAt());
    }

    /**
     * 将当前数据转换为机器人渠道实例VO。
     *
     * @param values 值集合
     * @return 匹配到的机器人渠道实例VO列表
     */
    public static List<BotChannelInstanceVO> toBotChannelInstanceVO(List<BotChannelInstanceDTO> values) {
        return values.stream().map(AdminBotChannelViewAssembler::toBotChannelInstanceVO).toList();
    }

    /**
     * 将当前数据转换为OneBot账号探测VO。
     *
     * @param oneBotAccountProbe OneBot账号探测
     * @return 匹配或构造出的结果，无法取得时返回 null
     */
    public static OneBotAccountProbeVO toOneBotAccountProbeVO(OneBotAccountProbeDTO oneBotAccountProbe) {
        if (oneBotAccountProbe == null)
            return null;
        return new OneBotAccountProbeVO(oneBotAccountProbe.botAccountId());
    }

}
