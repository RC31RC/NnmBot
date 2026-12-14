package com.nnm.bot.core.config;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/** 单个 JVM 可复用的模板查询条数及最大复用时间。 */
@ConfigurationProperties("nnm.template-cache")
public record CommandTemplateCacheProperties(
    @DefaultValue("128")
    int capacity,
    @DefaultValue("30s")
    Duration ttl) {
    /** 模板缓存必须有限，过期时间至少为一毫秒。 */
    public CommandTemplateCacheProperties {
        if (capacity < 1 || ttl == null || ttl.toMillis() < 1) {
            throw new IllegalArgumentException("Invalid nnm.template-cache capacity or ttl");
        }
    }
}
