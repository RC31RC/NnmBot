package com.nnm.bot.core.channel.model;

import com.nnm.bot.core.channel.constant.BotPlatform;

/** 身份和路由只需这些元数据，不接触连接凭据。 */
public record BotChannelInstanceMetadata(BotPlatform platform, String instanceId, String botAccountId,
    boolean enabled) {
    /**
     * 使用给定数据构造机器人渠道实例元数据。
     *
     * @param record 记录
     * @return 机器人渠道实例元数据
     */
    public static BotChannelInstanceMetadata of(BotChannelInstanceRecord record) {
        return new BotChannelInstanceMetadata(record.platform(), record.instanceId(), record.botAccountId(),
            record.enabled());
    }
}
