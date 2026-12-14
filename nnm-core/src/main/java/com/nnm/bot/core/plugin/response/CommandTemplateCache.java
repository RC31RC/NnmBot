package com.nnm.bot.core.plugin.response;

import com.nnm.bot.core.config.CommandTemplateCacheProperties;
import com.nnm.bot.core.plugin.api.CommandTemplateDTO;
import com.nnm.bot.core.plugin.constant.CommandTemplateScene;
import jakarta.annotation.PreDestroy;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Supplier;
import com.nnm.bot.core.metrics.BotMetrics;
import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.beans.factory.annotation.Autowired;
import org.cache2k.Cache;
import org.cache2k.Cache2kBuilder;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/** 在当前节点合并相同模板查询，缓存启用模板及未命中结果。 */
@Component
@EnableConfigurationProperties(CommandTemplateCacheProperties.class)
public class CommandTemplateCache {
    private final AtomicLong generation = new AtomicLong();
    /** 可选的节点缓存与实际加载指标。 */
    @Autowired(required = false)
    private MeterRegistry metrics;
    private final Cache<Key, Optional<CommandTemplateDTO>> templates;

    /** 从查询开始计时，避免慢查询延长旧版本的可见期。 */
    public CommandTemplateCache(CommandTemplateCacheProperties properties) {
        long ttlMillis = properties.ttl().toMillis();
        templates = new Cache2kBuilder<Key, Optional<CommandTemplateDTO>>() {}
            .entryCapacity(properties.capacity()).sharpExpiry(true)
            .expiryPolicy((key, value, start, previous) -> start + ttlMillis).build();
    }

    /** 主题和群组使用不同的键空间，事务内直接查询以隔离未提交的配置。 */
    public Optional<CommandTemplateDTO> lookup(Long themeId, Long groupId, String commandCode, CommandTemplateScene scene,
        Supplier<Optional<CommandTemplateDTO>> query) {
        if (TransactionSynchronizationManager.isActualTransactionActive()) {
            return query.get();
        }
        Key key = new Key(generation.get(), themeId, groupId, commandCode, scene.code());
        BotMetrics.event(metrics, "template.request");
        return templates.computeIfAbsent(key, ignored -> {
            BotMetrics.event(metrics, "template.load");
            long start = System.nanoTime();
            try {
                return query.get();
            } finally {
                BotMetrics.duration(metrics, "templateLoad", System.nanoTime() - start);
            }
        });
    }

    /** 切换版本后，仍在运行的旧查询只会填充旧键；由容量和 TTL 回收。 */
    public void invalidate() {
        generation.incrementAndGet();
    }

    /** 关闭本实例的过期计时器。 */
    @PreDestroy
    public void close() {
        templates.close();
    }

    /** 每次查询只指定主题或群组之一。 */
    private record Key(long generation, Long themeId, Long groupId, String commandCode, String sceneCode) {
    }
}
