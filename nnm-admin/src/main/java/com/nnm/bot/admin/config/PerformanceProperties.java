package com.nnm.bot.admin.config;

import jakarta.annotation.PostConstruct;
import java.time.Duration;
import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/** 仅管理端使用的实例上报周期和快照有效期。 */
@Component
@Getter
@Setter
@ConfigurationProperties("nnm.admin.performance")
public class PerformanceProperties {
    /** 所有实例可分配给本项目的总连接数，0 表示未指定，仅告警不更改池大小。 */
    private int databaseConnectionBudget;
    /** 两轮上报之间的间隔，默认 5 秒。 */
    private Duration interval = Duration.ofSeconds(5);
    /** 每个实例独立过期，默认 20 秒。 */
    private Duration ttl = Duration.ofSeconds(20);
    /** 管理端查询共享快照的最大等待时间，默认 500 毫秒。 */
    private Duration readTimeout = Duration.ofMillis(500);
    /** 同节点多个管理页面合并读取的时间，默认 1 秒。 */
    private Duration readInterval = Duration.ofSeconds(1);

    /** 防止过密轮询、超时堆积或正常上报间隙出现过期。 */
    @PostConstruct
    public void validate() {
        if (databaseConnectionBudget < 0 || interval == null || interval.compareTo(Duration.ofSeconds(1)) < 0
            || ttl == null || ttl.compareTo(interval.multipliedBy(2)) < 0
            || readTimeout == null || readTimeout.toMillis() < 1 || readInterval == null
            || readInterval.compareTo(readTimeout) < 0 || readInterval.compareTo(interval) > 0)
            throw new IllegalArgumentException("Invalid nnm.admin.performance configuration");
    }
}
