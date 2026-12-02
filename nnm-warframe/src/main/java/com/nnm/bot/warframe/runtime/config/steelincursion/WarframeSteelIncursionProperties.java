package com.nnm.bot.warframe.runtime.config.steelincursion;

import com.nnm.bot.warframe.runtime.client.steelincursion.WarframeSteelIncursionHttpExchange;
import jakarta.annotation.PostConstruct;
import java.net.URI;
import java.time.Duration;
import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;

/** browse.wf 钢铁侵袭排期的独立来源与刷新配置。 */
@Getter
@Setter
@ConfigurationProperties(prefix = "warframe.pull.steel-incursions")
public class WarframeSteelIncursionProperties {
    private static final URI DEFAULT_URI = URI.create(WarframeSteelIncursionHttpExchange.DEFAULT_URL);
    /** 可选的部署覆盖地址；为空时由声明式接口提供默认地址。 */
    private URI url;
    /** 成功快照的刷新周期。 */
    private Duration refreshInterval = Duration.ofDays(10);
    /** 来源失败后的本地重试周期。 */
    private Duration retryInterval = Duration.ofMinutes(1);
    /** 每次快照保留的未来排期跨度。 */
    private Duration dataWindow = Duration.ofDays(5);
    /** 单次来源响应的最大字节数。 */
    private long maxResponseBytes = 5 * 1024 * 1024L;

    /** @return 实际请求地址，供诊断和管理端显示使用。 */
    public URI requestUrl() {
        return url == null ? DEFAULT_URI : url;
    }

    /** 启动时校验上游地址、独立刷新周期和输入容量限制。 */
    @PostConstruct
    public void validate() {
        URI endpoint = requestUrl();
        if (endpoint.getHost() == null || !"https".equalsIgnoreCase(endpoint.getScheme()))
            throw new IllegalArgumentException("Invalid warframe.pull.steel-incursions.url");
        if (invalid(refreshInterval) || invalid(retryInterval) || invalid(dataWindow)
            || dataWindow.toSeconds() % Duration.ofDays(1).toSeconds() != 0 || dataWindow.toDays() > 30
            || maxResponseBytes < 1 || maxResponseBytes >= Integer.MAX_VALUE)
            throw new IllegalArgumentException("Invalid warframe.pull.steel-incursions configuration");
    }

    /** @param duration 待校验的刷新或重试周期。 @return 周期未配置或不为正数时返回真。 */
    private static boolean invalid(Duration duration) {
        return duration == null || duration.isZero() || duration.isNegative();
    }
}
