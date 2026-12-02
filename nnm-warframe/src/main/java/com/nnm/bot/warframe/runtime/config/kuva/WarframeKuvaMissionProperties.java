package com.nnm.bot.warframe.runtime.config.kuva;

import com.nnm.bot.warframe.runtime.client.kuva.WarframeKuvaMissionHttpExchange;
import jakarta.annotation.PostConstruct;
import java.net.URI;
import java.time.Duration;
import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;

/** 赤毒任务独立结构化数据源及轮询配置。 */
@Getter
@Setter
@ConfigurationProperties(prefix = "warframe.pull.kuva-missions")
public class WarframeKuvaMissionProperties {
    private static final URI DEFAULT_URI = URI.create(WarframeKuvaMissionHttpExchange.DEFAULT_URL);
    private Duration interval = Duration.ofMinutes(2);
    /** 可选的部署覆盖地址；为空时由声明式接口提供默认地址。 */
    private URI url;
    private long maxBytes = 4_194_304L;

    /** @return 实际请求地址，供诊断和管理端显示使用。 */
    public URI requestUrl() {
        return url == null ? DEFAULT_URI : url;
    }

    /** 校验赤毒任务来源的 URL、周期及响应限制。 */
    @PostConstruct
    public void validate() {
        URI endpoint = requestUrl();
        if (interval == null || interval.isZero() || interval.isNegative() || endpoint.getHost() == null
            || !"https".equalsIgnoreCase(endpoint.getScheme()) || maxBytes <= 0 || maxBytes > 8_388_608L)
            throw new IllegalArgumentException("Invalid warframe.pull.kuva-missions configuration");
    }
}
