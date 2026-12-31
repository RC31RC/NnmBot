package com.nnm.bot.core.config;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * 机器人单实例的缓存与刷新参数。容量以条为单位。冷却记录的保留时间与命令的实际冷却时长分开管理。 拓扑按周期复查，观察数据只在合并窗口内省略重复写入。
 */
@ConfigurationProperties("nnm.cache.bot")
public record BotCacheProperties(
    // 消息到达时间和重复投递识别。
    @DefaultValue("10m") Duration replayRetention, @DefaultValue("16384") int replayCapacity,

    // 命令冷却索引。
    @DefaultValue("24h") Duration cooldownRetention, @DefaultValue("8192") int cooldownCapacity,

    // 群与机器人拓扑刷新、观察记录的清理和写入合并。
    @DefaultValue("60s") Duration topologyRefresh, @DefaultValue("30d") Duration observationRetention,
    @DefaultValue("30s") Duration observationTouchInterval, @DefaultValue("8192") int observationTouchCapacity,

    // 最近有效群名片。
    @DefaultValue("24h") Duration memberNameRetention, @DefaultValue("16384") int memberNameCapacity) {

    /** 校验缓存上限、有效期及观察记录的合并窗口。 */
    public BotCacheProperties {
        for (Duration cacheDuration : new Duration[] {replayRetention, cooldownRetention, topologyRefresh,
            observationRetention, observationTouchInterval, memberNameRetention}) {
            if (cacheDuration == null || cacheDuration.toMillis() < 1)
                throw new IllegalArgumentException("机器人缓存有效期必须为正数");
        }
        if (replayCapacity < 1 || cooldownCapacity < 1 || observationTouchCapacity < 1 || memberNameCapacity < 1)
            throw new IllegalArgumentException("机器人缓存容量必须为正数");
        if (observationTouchInterval.compareTo(observationRetention) >= 0) {
            throw new IllegalArgumentException("观察时间合并间隔必须小于观察数据有效期");
        }
    }
}
