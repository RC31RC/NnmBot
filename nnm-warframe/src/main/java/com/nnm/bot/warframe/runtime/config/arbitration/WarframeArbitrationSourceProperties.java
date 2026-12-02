package com.nnm.bot.warframe.runtime.config.arbitration;

import com.nnm.bot.warframe.runtime.client.arbitration.WarframeArbitrationHttpExchange;
import jakarta.annotation.PostConstruct;
import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import java.net.URI;
import java.time.Duration;
import java.util.List;

/** 仲裁排期来源覆盖、刷新策略和输入预算。 */
@Getter
@Setter
@ConfigurationProperties(prefix = "warframe.pull.arbitration")
public class WarframeArbitrationSourceProperties {
    private static final URI DEFAULT_URI = URI.create(WarframeArbitrationHttpExchange.DEFAULT_URL);

    /** 可选的部署覆盖地址；为空时由声明式接口提供默认地址。 */
    private URI url;
    /** 成功拉取后的刷新间隔；失败使用独立重试间隔。 */
    private Duration refreshInterval = Duration.ofDays(10);
    /** 定时任务检查间隔，也是失败后再次尝试的最迟等待时长。 */
    private Duration retryInterval = Duration.ofMinutes(1);
    /** 每次仅解析并保留 UTC 今日起的排期窗口。 */
    private Duration dataWindow = Duration.ofDays(20);
    private int maxRecords = 50_000;
    private long maxResponseBytes = 5 * 1024 * 1024L;

    /** @return 实际请求地址，供诊断和管理端显示使用。 */
    public URI requestUrl() {
        return url == null ? DEFAULT_URI : url;
    }

    /**
     * 校验当前配置或输入是否满足业务约束。
     */
    @PostConstruct
    public void validate() {
        URI endpoint = requestUrl();
        if (endpoint.getScheme() == null || !List.of("http", "https").contains(endpoint.getScheme())
            || endpoint.getHost() == null || endpoint.getUserInfo() != null || endpoint.getFragment() != null
            || invalid(refreshInterval) || invalid(retryInterval) || invalid(dataWindow)
            || dataWindow.compareTo(Duration.ofDays(60)) > 0 || maxRecords < 1 || maxRecords > 100_000
            || maxResponseBytes < 1 || maxResponseBytes >= Integer.MAX_VALUE) {
            throw new IllegalArgumentException("Invalid warframe.pull.arbitration configuration");
        }
    }

    /**
     * 构造包含明确输入位置的解析失败异常。
     *
     * @param value 待处理的字段值。
     * @return 满足构造包含明确输入位置的解析失败异常时为真，否则为假。
     */
    private static boolean invalid(Duration value) {
        return value == null || value.isNegative() || value.isZero();
    }
}
