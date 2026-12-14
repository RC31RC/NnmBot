package com.nnm.bot.warframe.runtime.config.twitch;

import jakarta.annotation.PostConstruct;
import java.net.URI;
import java.time.Duration;
import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;

/** 独立的 Twitch 掉宝公开目录连接与时效。 */
@Getter
@Setter
@ConfigurationProperties("warframe.pull.twitch-drops")
public class WarframeTwitchDropsProperties {
    /** Drops Alerts 文档提供的只读 JSON 接口根地址。 */
    private URI baseUrl = URI.create("https://dropsalerts.com");
    /** 单次读取预算，默认 8 秒。 */
    private Duration readTimeout = Duration.ofSeconds(8);
    /** 接口返回全游戏目录，默认最多读取 4 MiB。 */
    private long maxResponseBytes = 4 * 1024 * 1024;
    /** 匿名每 IP 每 5 分钟限一次。集群按需请求默认留 1 分钟余量。 */
    private Duration minimumRefreshInterval = Duration.ofMinutes(6);
    /** 按上游扫描时间计算，超过 30 分钟的快照无法继续当作当前目录。 */
    private Duration maximumSnapshotAge = Duration.ofMinutes(30);

    /** 启动时校验接口地址、响应预算和匿名接口限额。 */
    @PostConstruct
    public void validate() {
        if (baseUrl == null || baseUrl.getHost() == null || baseUrl.getUserInfo() != null || baseUrl.getQuery() != null
            || baseUrl.getFragment() != null || !("https".equalsIgnoreCase(baseUrl.getScheme())
                || "http".equalsIgnoreCase(baseUrl.getScheme()))) {
            throw new IllegalArgumentException("Invalid warframe.pull.twitch-drops base URL");
        }
        if (readTimeout == null || readTimeout.isZero() || readTimeout.isNegative()
            || maxResponseBytes < 1024 || maxResponseBytes > 16 * 1024 * 1024
            || minimumRefreshInterval == null || minimumRefreshInterval.compareTo(Duration.ofMinutes(5)) < 0
            || maximumSnapshotAge == null || maximumSnapshotAge.compareTo(minimumRefreshInterval) <= 0) {
            throw new IllegalArgumentException("Invalid warframe.pull.twitch-drops request or cache budget");
        }
    }
}
