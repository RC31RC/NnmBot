package com.nnm.bot.core.channel.port;

import com.nnm.bot.core.channel.constant.BotPlatform;

/** 仅检查渠道实例的命令授权，供帮助、命令回复与主动推送共用。 */
public interface BotInstanceCommandCapability {
    /** 根据当前配置判断指定账号是否可提供此命令，未配置、已停用或无授权均返回 false。 */
    boolean canHandle(BotPlatform platform, String botAccountId, String commandCode);
}
