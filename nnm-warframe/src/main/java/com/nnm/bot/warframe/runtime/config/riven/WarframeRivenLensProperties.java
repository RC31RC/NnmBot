package com.nnm.bot.warframe.runtime.config.riven;

import jakarta.annotation.PostConstruct;
import java.net.URI;
import java.time.Duration;
import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;

/** RivenLens 按武器查询的开关及单次请求预算。 */
@Getter
@Setter
@ConfigurationProperties("warframe.pull.riven-lens")
public class WarframeRivenLensProperties {
    /** 默认从 RivenLens 读取武器推荐。 */
    private boolean enabled = true;
    /** RivenLens 公开页面所使用的接口根地址。 */
    private URI baseUrl = URI.create("https://rivenlens.com");
    /** 单次读取预算，默认 4 秒。 */
    private Duration readTimeout = Duration.ofSeconds(4);
    /** 单次响应容量，默认 128 KiB。 */
    private int maxResponseBytes = 128 * 1024;
    /** 集群每分钟最多发送六个后台请求。 */
    private int requestsPerMinute = 6;

    /** 启动时校验来源及请求预算。 */
    @PostConstruct
    public void validate() {
        if (baseUrl == null || baseUrl.getHost() == null || baseUrl.getUserInfo() != null || baseUrl.getQuery() != null
            || baseUrl.getFragment() != null
            || !("https".equalsIgnoreCase(baseUrl.getScheme()) || "http".equalsIgnoreCase(baseUrl.getScheme()))
            || requestsPerMinute < 1 || requestsPerMinute > 30 || maxResponseBytes < 1024
            || maxResponseBytes > 1024 * 1024) {
            throw new IllegalArgumentException("Invalid warframe.pull.riven-lens configuration");
        }
    }
}
