package com.nnm.bot.core.plugin.execution;

import com.nnm.bot.core.group.domain.BotGroupMember;
import com.nnm.bot.core.config.BotCacheProperties;
import jakarta.annotation.PostConstruct;
import com.nnm.bot.core.group.service.BotGroupCommandContext;
import com.nnm.bot.core.group.service.BotGroupCommandContextResolver;
import com.nnm.bot.core.group.service.BotGroupMemberIdentityResolver;
import com.nnm.bot.core.messaging.model.BotMessageContext;
import com.nnm.bot.core.plugin.api.CommandCooldownGuard;
import com.nnm.bot.core.plugin.api.CommandDescriptor;
import jakarta.annotation.PreDestroy;
import jakarta.annotation.Resource;
import java.time.Duration;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import org.cache2k.Cache;
import org.cache2k.Cache2kBuilder;
import org.cache2k.CacheManager;
import org.springframework.stereotype.Component;

/** 单 JVM 冷却实现，身份归一只改变 key，不把冷却扩展为 Redis 状态。 */
@Component
public class Cache2kCommandCooldownGuard implements CommandCooldownGuard, AutoCloseable {

    @Resource
    private BotCacheProperties botCacheProperties;
    private CacheManager cacheManager;
    private Cache<String, Long> executions;
    @Resource
    private BotGroupCommandContextResolver botGroupCommandContextResolver;
    @Resource
    private BotGroupMemberIdentityResolver botGroupMemberIdentityResolver;

    /** 初始化cache2k命令冷却保护器使用的本地缓存与失效策略。 */
    @PostConstruct
    public void initialize() {
        cacheManager = CacheManager.getInstance("nnm-command-cooldown-" + UUID.randomUUID());
        executions = Cache2kBuilder.of(String.class, Long.class).manager(cacheManager).name("executions")
            .entryCapacity(botCacheProperties.cooldownCapacity())
            .expireAfterWrite(botCacheProperties.cooldownRetention()).build();
    }

    /**
     * 检查{@code try}获取是否满足条件。
     *
     * @param context 当前操作使用的机器人消息上下文
     * @param descriptor 描述符
     * @param cooldownSeconds 冷却秒数
     * @return 检查通过时返回 true
     */
    @Override
    public boolean tryAcquire(BotMessageContext context, CommandDescriptor descriptor, long cooldownSeconds) {
        if (cooldownSeconds <= 0) {
            return true;
        }
        String key = cooldownKey(context, descriptor);
        long now = System.nanoTime();
        long cooldown = Duration.ofSeconds(cooldownSeconds).toNanos();
        // cache2k 按 key 原子处理，互不相关的群组和成员不争用一个 JVM 全局锁。
        return executions.invoke(key, entry -> {
            Long previous = entry.exists() ? entry.getValue() : null;
            if (previous != null && now - previous < cooldown)
                return false;
            entry.setValue(now);
            return true;
        });
    }

    /**
     * 返回冷却键。
     *
     * @param botMessageContext 机器人消息上下文
     * @param descriptor 描述符
     * @return 对应的冷却键
     */
    private String cooldownKey(BotMessageContext botMessageContext, CommandDescriptor descriptor) {
        Optional<BotGroupCommandContext> group = botGroupCommandContextResolver == null
            ? Optional.<BotGroupCommandContext>empty() : botGroupCommandContextResolver.resolve(botMessageContext);
        if (group.isPresent()) {
            Optional<BotGroupMember> member = botGroupMemberIdentityResolver == null ? Optional.<BotGroupMember>empty()
                : botGroupMemberIdentityResolver.findByContext(group.get().group().getId(), botMessageContext);
            String identity = member.filter(item -> item.getId() != null).map(item -> "member:" + item.getId())
                .orElseGet(() -> "native:" + botMessageContext.platform().name() + ":" + botMessageContext.senderId());
            return encodeComponents("group", Long.toString(group.get().group().getId()), identity,
                descriptor.code().strip().toLowerCase(Locale.ROOT));
        }
        return encodeComponents("private", botMessageContext.platform().name(), botMessageContext.botAccountId(),
            botMessageContext.scope().name(), botMessageContext.conversationId(), botMessageContext.senderId(),
            descriptor.code().strip().toLowerCase(Locale.ROOT));
    }

    /**
     * 编码组件。
     *
     * @param components 组件
     * @return 编码组件文本
     */
    private static String encodeComponents(String... components) {
        StringBuilder encoded = new StringBuilder();
        for (String component : components) {
            if (component == null) {
                encoded.append("-1:");
            } else {
                encoded.append(component.length()).append(':').append(component);
            }
        }
        return encoded.toString();
    }

    /** 释放cache2k命令冷却保护器持有的资源。 */
    @PreDestroy
    @Override
    public void close() {
        if (cacheManager != null)
            cacheManager.close();
    }
}
