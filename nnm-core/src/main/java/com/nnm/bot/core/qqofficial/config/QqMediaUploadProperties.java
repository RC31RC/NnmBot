package com.nnm.bot.core.qqofficial.config;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * QQ 分片传输的 JVM 并发预算，以及已上传素材引用的短期缓存。
 *
 * @param partWorkers 分片并行工作数
 * @param partQueueCapacity 分片等待队列容量
 * @param cacheCapacity 素材引用缓存容量
 * @param maxCacheAge 素材引用最大缓存时长
 */
@ConfigurationProperties("nnm.bot.channels.qq.media-upload")
public record QqMediaUploadProperties(@DefaultValue("4") int partWorkers, @DefaultValue("8") int partQueueCapacity,
    @DefaultValue("512") int cacheCapacity, @DefaultValue("10m") Duration maxCacheAge) {

    /**
     * 初始化QQ媒体上传持有的状态与依赖。
     *
     * @param partWorkers 部分{@code Workers}
     * @param partQueueCapacity 部分队列容量
     * @param cacheCapacity 缓存容量
     * @param maxCacheAge 本次操作使用的最大缓存年龄
     */
    public QqMediaUploadProperties {
        if (partWorkers < 1 || partWorkers > 16 || partQueueCapacity < partWorkers || cacheCapacity < 1
            || maxCacheAge == null || maxCacheAge.toMillis() < 1)
            throw new IllegalArgumentException("QQ 分片并发、队列或素材缓存配置无效");
    }
}
