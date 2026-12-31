package com.nnm.bot.warframe.runtime.config.worldstate;

import jakarta.annotation.PostConstruct;
import java.net.URI;
import java.time.Duration;
import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;

/** oracle 入侵任务类型仅用于补充官方 PHP 未提供的双方任务类型。 */
@Getter
@Setter
@ConfigurationProperties(prefix = "warframe.pull.invasion-missions")
public class WarframeInvasionProperties {
    /** Oracle 入侵单次读取上限，默认 55 秒，受世界状态补充阶段的共同截止时间约束。 */
    private Duration readTimeout = Duration.ofSeconds(55);
    private boolean enabled = true;
    private URI url = URI.create("https://oracle.browse.wf/invasions");
    private long maxBytes = 1_048_576L;

    /** 校验独立补充源配置，不能因此放宽官方 PHP 请求限制。 */
    @PostConstruct
    public void validate() {
        if (url == null || url.getHost() == null || !"https".equalsIgnoreCase(url.getScheme()) || readTimeout == null
            || !readTimeout.isPositive() || maxBytes <= 0 || maxBytes > 8_388_608L)
            throw new IllegalArgumentException("Invalid warframe.pull.invasion-missions configuration");
    }
}
