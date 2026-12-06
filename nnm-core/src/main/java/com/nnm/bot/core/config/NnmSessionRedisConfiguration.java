package com.nnm.bot.core.config;

import cn.hutool.core.text.CharSequenceUtil;
import org.redisson.Redisson;
import org.redisson.api.RedissonClient;
import org.redisson.config.Config;
import org.redisson.config.SingleServerConfig;
import org.redisson.spring.data.connection.RedissonConnectionFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.data.redis.autoconfigure.DataRedisProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import org.springframework.data.redis.connection.RedisConnectionFactory;

/** 会话存储使用独立连接池；逻辑数据库不隔离内存或淘汰策略。 */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(DataRedisProperties.class)
public class NnmSessionRedisConfiguration {
    /**
     * 创建仅供应用会话存储使用的独立 Redis 客户端。
     *
     * @param sessionRedisProperties 会话 Redis 的地址、认证、逻辑库与超时配置
     * @return 会话存储使用的 Redisson 客户端
     */
    @Bean(destroyMethod = "shutdown")
    public RedissonClient nnmSessionRedis(DataRedisProperties sessionRedisProperties) {
        Config redissonConfiguration =
            new Config().setThreads(2).setNettyThreads(1).setUsername(sessionRedisProperties.getUsername());
        String password = sessionRedisProperties.getPassword();
        redissonConfiguration.setPassword(CharSequenceUtil.isBlank(password) ? null : password);
        SingleServerConfig serverConfiguration = redissonConfiguration.useSingleServer()
            .setAddress((sessionRedisProperties.getSsl().isEnabled() ? "rediss://" : "redis://")
                + sessionRedisProperties.getHost() + ":" + sessionRedisProperties.getPort())
            .setDatabase(sessionRedisProperties.getDatabase()).setConnectionMinimumIdleSize(1).setConnectionPoolSize(8)
            .setSubscriptionConnectionMinimumIdleSize(1).setSubscriptionConnectionPoolSize(2);
        if (sessionRedisProperties.getTimeout() != null)
            serverConfiguration.setTimeout(Math.toIntExact(sessionRedisProperties.getTimeout().toMillis()));
        if (sessionRedisProperties.getConnectTimeout() != null)
            serverConfiguration
                .setConnectTimeout(Math.toIntExact(sessionRedisProperties.getConnectTimeout().toMillis()));
        return Redisson.create(redissonConfiguration);
    }

    /**
     * 为应用会话 Redis 装配 Spring Data 连接工厂。
     *
     * @param sessionRedisClient 应用会话使用的 Redis 客户端
     * @return 供 Spring Data Redis 使用的会话连接工厂
     */
    @Bean
    @Primary
    public RedisConnectionFactory
        nnmSessionRedisConnectionFactory(@Qualifier("nnmSessionRedis") RedissonClient sessionRedisClient) {
        return new RedissonConnectionFactory(sessionRedisClient);
    }
}
