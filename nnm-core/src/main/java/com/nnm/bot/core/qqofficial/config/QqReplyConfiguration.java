package com.nnm.bot.core.qqofficial.config;

import com.nnm.bot.core.qqofficial.api.QqOfficialMediaCache;
import java.time.Clock;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;

/** 启用 QQ 官方回复窗口及账号能力白名单配置。 */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(QqReplyProperties.class)
public class QqReplyConfiguration {
    /** @param qqMediaUploadProperties 富媒体引用缓存配置；@return 该节点的缓存 */
    @Bean(destroyMethod = "close")
    public QqOfficialMediaCache qqOfficialMediaCache(QqMediaUploadProperties qqMediaUploadProperties) {
        return new QqOfficialMediaCache(qqMediaUploadProperties);
    }

    /**
     * 返回QQ回复时钟。
     *
     * @return 时钟
     */
    @Bean
    @Primary
    public Clock qqReplyClock() {
        return Clock.systemUTC();
    }
}
