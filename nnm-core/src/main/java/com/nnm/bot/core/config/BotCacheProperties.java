package com.nnm.bot.core.config;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/** 机器人缓存配置。群名片默认从最近有效写入保留 24 小时，每实例最多 16384 条。 */
@ConfigurationProperties("nnm.cache.bot")
public record BotCacheProperties(@DefaultValue("10m") Duration replayRetention,
    @DefaultValue("16384") int replayCapacity, @DefaultValue("24h") Duration cooldownRetention,
    @DefaultValue("8192") int cooldownCapacity, @DefaultValue("60s") Duration topologyRefresh,
    @DefaultValue("30d") Duration observationRetention, @DefaultValue("30s") Duration observationTouchInterval,
    @DefaultValue("8192") int observationTouchCapacity, @DefaultValue("24h") Duration memberNameRetention,
    @DefaultValue("16384") int memberNameCapacity) {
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
