package com.nnm.bot.core.config;

import cn.hutool.core.text.CharSequenceUtil;

import com.zaxxer.hikari.HikariPoolMXBean;
import io.github.rdt.spring.config.RdtProperties;
import io.github.rdt.spring.config.RdtInstanceProperties;
import io.github.rdt.spring.runtime.DatabasePressureProbe;
import com.zaxxer.hikari.HikariDataSource;
import javax.sql.DataSource;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;

/** 注册集群运行参数，并将数据库压力接入分布式任务调度。 */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties({ClusterProperties.class, BotNotificationProperties.class})
public class ClusterConfiguration {
    /**
     * 计算本进程 Hikari 连接池的最高使用率，供 RDT 调度避让。
     *
     * @param sources 当前应用的数据源集合
     * @return 活跃连接比例；没有可用连接池指标时返回 -1
     */
    @Bean
    public DatabasePressureProbe rdtDatabasePressure(ObjectProvider<DataSource> sources) {
        return () -> sources.stream().filter(HikariDataSource.class::isInstance).map(HikariDataSource.class::cast)
            .mapToDouble(source -> {
                HikariPoolMXBean pool = source.getHikariPoolMXBean();
                if (pool == null) {
                    return -1;
                }
                // 数据库端可能先达到连接上限，持续有等待者也应触发 RDT 避让。
                if (pool.getThreadsAwaitingConnection() > 0) {
                    return 1;
                }
                return (double)pool.getActiveConnections() / source.getMaximumPoolSize();
            }).max().orElse(-1);
    }

    /**
     * 初始化集群配置持有的状态与依赖。
     *
     * @param rdtProperties 配置项
     * @param rdtInstanceProperties 实例
     */
    public ClusterConfiguration(RdtProperties rdtProperties, RdtInstanceProperties rdtInstanceProperties) {
        if (rdtInstanceProperties.id() == null || CharSequenceUtil.isBlank(rdtInstanceProperties.id())) {
            throw new IllegalArgumentException("rdt.instance.id is required for reliable broadcast recovery");
        }
        if (!rdtProperties.enabled() || !rdtProperties.queue().enabled() || !rdtProperties.schedule().enabled()) {
            throw new IllegalArgumentException(
                "NnmBot requires Redis-backed RDT queue and schedule, including single-instance deployments");
        }
    }
}
