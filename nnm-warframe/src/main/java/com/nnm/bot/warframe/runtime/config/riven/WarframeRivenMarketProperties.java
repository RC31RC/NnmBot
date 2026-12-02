package com.nnm.bot.warframe.runtime.config.riven;

import jakarta.annotation.PostConstruct;
import java.time.Duration;
import java.util.List;
import java.util.Set;
import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;

/** 紫卡热门榜的跨平台样本预算与共享缓存时长。 */
@Getter
@Setter
@ConfigurationProperties("warframe.pull.riven-market")
public class WarframeRivenMarketProperties {
    /** 每个平台只读取一个高价和一个低价窗口；默认 PC、Xbox。 */
    private List<String> platforms = List.of("pc", "xbox");
    /** 同武器两种卡型共享一份上游采样，默认缓存 15 分钟。 */
    private Duration sampleTtl = Duration.ofMinutes(15);

    /** 校验平台及请求窗口上限。 */
    @PostConstruct
    public void validate() {
        if (platforms == null || platforms.isEmpty() || platforms.size() > 4
            || platforms.stream().distinct().count() != platforms.size()
            || !Set.of("pc", "xbox", "ps4", "switch", "mobile").containsAll(platforms) || sampleTtl == null
            || sampleTtl.compareTo(Duration.ofMinutes(5)) < 0 || sampleTtl.compareTo(Duration.ofHours(2)) > 0)
            throw new IllegalArgumentException("Invalid warframe.pull.riven-market configuration");
    }
}
