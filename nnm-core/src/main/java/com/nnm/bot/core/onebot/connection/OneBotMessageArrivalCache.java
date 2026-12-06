package com.nnm.bot.core.onebot.connection;

import com.nnm.bot.core.config.BotCacheProperties;
import com.nnm.bot.common.error.SystemException;
import com.nnm.bot.core.channel.constant.BotChannelErrorCode;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import jakarta.annotation.Resource;
import java.util.UUID;
import org.cache2k.Cache;
import org.cache2k.Cache2kBuilder;
import org.springframework.stereotype.Component;

/** 在 Shiro 排队前记录本机接收时间；不依赖跨线程 ThreadLocal 或平台时钟。 */
@Component
public class OneBotMessageArrivalCache {
    @Resource
    private BotCacheProperties botCacheProperties;
    private Cache<Key, Long> arrivals;

    /** 初始化OneBot消息到达缓存使用的本地缓存与失效策略。 */
    @PostConstruct
    public void initialize() {
        arrivals = new Cache2kBuilder<Key, Long>() {}.name("nnm-onebot-arrivals-" + UUID.randomUUID())
            .entryCapacity(botCacheProperties.replayCapacity()).strictEviction(true)
            .expireAfterWrite(botCacheProperties.replayRetention()).build();
    }

    /**
     * 处理记录相关状态。
     *
     * @param sessionId 会话标识
     * @param accountId 账号标识
     * @param messageId 消息标识
     * @param receivedAt 接收时间时间
     */
    public void record(String sessionId, String accountId, String messageId, long receivedAt) {
        arrivals.putIfAbsent(new Key(sessionId, accountId, messageId), receivedAt);
    }

    /**
     * 计算或读取接收时间时间。
     *
     * @param sessionId 会话标识
     * @param accountId 账号标识
     * @param messageId 消息标识
     * @return 接收时间时间
     */
    public long receivedAt(String sessionId, String accountId, String messageId) {
        Long receivedAt = arrivals.peek(new Key(sessionId, accountId, messageId));
        if (receivedAt == null) {
            throw new SystemException(BotChannelErrorCode.MESSAGE_ARRIVAL_EXPIRED,
                "OneBot arrival timestamp missing or expired");
        }
        return receivedAt;
    }

    /** 释放OneBot消息到达缓存持有的资源。 */
    @PreDestroy
    public void close() {
        arrivals.close();
    }

    private record Key(String sessionId, String accountId, String messageId) {
    }
}
