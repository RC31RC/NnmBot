package com.nnm.bot.warframe.runtime.config.arbitration;

import jakarta.annotation.PostConstruct;
import java.net.URI;
import java.time.Duration;
import java.util.Set;
import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;

/** 仲裁战绩来源的独立请求预算，排期和市场行情不共用此限速。 */
@Getter
@Setter
@ConfigurationProperties(prefix = "warframe.pull.arbitration-ratings")
public class WarframeArbitrationRatingProperties {
    /** 是否启用集群采集，关闭时仍允许读取最近发布的评级。 */
    private boolean enabled = true;
    /** 仲裁排行榜站点。 */
    private URI baseUrl = URI.create("https://arbi.wf.wiki");
    /** 每页的读取超时，默认十秒。 */
    private Duration readTimeout = Duration.ofSeconds(10);
    /** 串行请求之间的最短等待，默认一秒。 */
    private Duration requestInterval = Duration.ofSeconds(1);
    /** 日历或单页战绩的响应上限，默认 1 MiB。 */
    private long maxResponseBytes = 1024 * 1024L;

    /** 启动时拒绝不安全的来源地址及无界请求配置。 */
    @PostConstruct
    public void validate() {
        if (baseUrl == null || baseUrl.getHost() == null || !Set.of("http", "https").contains(baseUrl.getScheme())
            || baseUrl.getUserInfo() != null || baseUrl.getQuery() != null || baseUrl.getFragment() != null
            || readTimeout == null || !readTimeout.isPositive() || readTimeout.compareTo(Duration.ofMinutes(1)) > 0
            || requestInterval == null || requestInterval.compareTo(Duration.ofMillis(500)) < 0
            || requestInterval.compareTo(Duration.ofSeconds(10)) > 0 || maxResponseBytes < 1
            || maxResponseBytes > 4 * 1024 * 1024L)
            throw new IllegalArgumentException("仲裁战绩采集地址或请求预算无效");
    }
}
