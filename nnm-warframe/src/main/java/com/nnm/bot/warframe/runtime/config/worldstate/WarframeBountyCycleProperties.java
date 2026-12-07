package com.nnm.bot.warframe.runtime.config.worldstate;

import jakarta.annotation.PostConstruct;
import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import java.net.URI;

/** oracle.browse.wf 赏金轮换仅作为官方 PHP 缺失任务明细时的补充来源。 */
@Getter
@Setter
@ConfigurationProperties(prefix = "warframe.pull.bounty-cycle")
public class WarframeBountyCycleProperties {
    /** 是否允许读取补充接口；关闭后始终保留官方 PHP 原样解析结果。 */
    private boolean enabled = true;
    /** 社区补充接口地址，不参与官方静态成品导入。 */
    private URI url = URI.create("https://oracle.browse.wf/bounty-cycle");
    /** 希图斯同轮小帐篷任务的地址。 */
    private URI cetusCampUrl = URI.create("https://oracle.browse.wf/location-bounties");
    /** 该接口是很小的轮换 JSON，限制响应避免异常上游占用堆内存。 */
    private long maxBytes = 1_048_576L;

    /**
     * 校验当前配置或输入是否满足业务约束。
     */
    @PostConstruct
    public void validate() {
        if (!validUrl(url) || !validUrl(cetusCampUrl) || maxBytes <= 0
            || maxBytes > 8L * 1024 * 1024) {
            throw new IllegalArgumentException("Invalid warframe.pull.bounty-cycle configuration");
        }
    }

    /** @param source 上游地址；@return 是否为有主机名的 HTTP 或 HTTPS 地址 */
    private static boolean validUrl(URI source) {
        return source != null && source.getHost() != null
            && ("https".equalsIgnoreCase(source.getScheme()) || "http".equalsIgnoreCase(source.getScheme()));
    }
}
