package com.nnm.bot.warframe.runtime.config.worldstate;

import jakarta.annotation.PostConstruct;
import java.net.URI;
import java.nio.file.Path;
import java.time.Duration;
import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;

/** 奖励补充使用独立的超时、定时读取开关和单页大小限制。 */
@Getter
@Setter
@ConfigurationProperties(prefix = "warframe.pull.rotation-wiki")
public class WarframeRotationWikiProperties {
    /** 默认在后台核对英文站的周报。 */
    private boolean enabled = true;
    /** 关闭后仅处理浏览器导出，后台不再访问英文站。 */
    private boolean httpEnabled = true;
    /** 英文站源地址，测试可替换为本地服务。 */
    private URI baseUrl = URI.create("https://wiki.warframe.com");
    /** 每个调度周期仅读一个页面，默认相邻请求间隔五分钟。 */
    private Duration interval = Duration.ofMinutes(5);
    /** 拒绝访问或需要验证时全站至少暂停一小时，可配置。 */
    private Duration blockedDelay = Duration.ofHours(1);
    /** 同轮成功读取后最多等待十二小时再检查更正，实际换轮优先。 */
    private Duration reportInterval = Duration.ofHours(12);
    /** 运营人员保存的公开页面目录，只读取四个已知文件名。 */
    private Path reportDirectory = Path.of("data", "rotation-wiki");
    /** 每页请求最多等待 4 秒。 */
    private Duration timeout = Duration.ofSeconds(4);
    /** 单页最多读取 3 MiB。 */
    private long maxBytes = 3L * 1024 * 1024;

    /** 拒绝无效地址和无界读取配置。 */
    @PostConstruct
    void validate() {
        if (baseUrl == null || baseUrl.getHost() == null || !baseUrl.getScheme().matches("https?")
            || interval == null || !interval.isPositive() || blockedDelay == null || blockedDelay.compareTo(interval) < 0
            || reportDirectory == null || reportInterval == null || !reportInterval.isPositive()
            || timeout == null || !timeout.isPositive() || timeout.compareTo(Duration.ofSeconds(15)) > 0
            || maxBytes <= 0 || maxBytes > 8L * 1024 * 1024)
            throw new IllegalArgumentException("Invalid warframe.pull.rotation-wiki configuration");
    }
}
