package com.nnm.bot.warframe.runtime.config.worldstate;

import jakarta.annotation.PostConstruct;
import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import java.net.URI;
import java.time.Duration;

/** 官方世界状态缺少任务明细时使用的赏金补充来源。 */
@Getter
@Setter
@ConfigurationProperties(prefix = "warframe.pull.bounty-cycle")
public class WarframeBountyCycleProperties {
    /** 世界状态各补充分区并发执行，整轮等待上限为一分钟。 */
    private Duration supplementTimeout = Duration.ofMinutes(1);
    /** Oracle 赏金和营地单次读取上限，默认给同域限流等待和结果解析预留五秒。 */
    private Duration readTimeout = Duration.ofSeconds(55);
    /** 是否允许读取补充接口；关闭后始终保留官方 PHP 原样解析结果。 */
    private boolean enabled = true;
    /** 社区补充接口地址，不参与官方静态成品导入。 */
    private URI url = URI.create("https://oracle.browse.wf/bounty-cycle");
    /** 希图斯同轮小帐篷任务的地址。 */
    private URI cetusCampUrl = URI.create("https://oracle.browse.wf/location-bounties");
    /** 是否允许使用 wiki 补齐当前熔城据点任务，默认开启。 */
    private boolean fornaxWikiEnabled = true;
    /** 熔城补充使用站点发布的结构化页面数据。 */
    private URI fornaxWikiUrl = URI.create("https://worldstate.wf.wiki/");
    /** 熔城补充单次读取预算，默认 3 秒，失败由下次轮询重试。 */
    private Duration fornaxWikiTimeout = Duration.ofSeconds(3);
    /** 单次响应的字节上限，默认 1 MiB。 */
    private long maxBytes = 1_048_576L;

    /**
     * 校验当前配置或输入是否满足业务约束。
     */
    @PostConstruct
    public void validate() {
        if (supplementTimeout == null || !supplementTimeout.isPositive()
            || supplementTimeout.compareTo(Duration.ofMinutes(1)) > 0 || !validUrl(url) || !validUrl(cetusCampUrl)
            || !validUrl(fornaxWikiUrl) || fornaxWikiTimeout == null || !fornaxWikiTimeout.isPositive()
            || readTimeout == null || !readTimeout.isPositive() || maxBytes <= 0 || maxBytes > 8L * 1024 * 1024) {
            throw new IllegalArgumentException("Invalid warframe.pull.bounty-cycle configuration");
        }
    }

    /** @param source 上游地址；@return 是否为有主机名的 HTTP 或 HTTPS 地址 */
    private static boolean validUrl(URI source) {
        return source != null && source.getHost() != null
            && ("https".equalsIgnoreCase(source.getScheme()) || "http".equalsIgnoreCase(source.getScheme()));
    }
}
