package com.nnm.bot.warframe.runtime.config.worldstate;

import jakarta.annotation.PostConstruct;
import java.time.Duration;
import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;

/** Steam TennoGen 国区报价的本机刷新与过期配置。 */
@Getter
@Setter
@ConfigurationProperties("warframe.pull.steam-item-store")
public class WarframeSteamItemStoreProperties {
    /** 启用后仅在存在限时促销的世界状态中刷新。 */
    private boolean enabled = true;
    /** 上次成功取价后至少等待 15 分钟再请求。 */
    private Duration refreshInterval = Duration.ofMinutes(15);
    /** 本机检查和失败重试周期，默认 1 分钟。 */
    private Duration retryInterval = Duration.ofMinutes(1);
    /** 报价自成功采集起最长保留 30 分钟。 */
    private Duration maxAge = Duration.ofMinutes(30);

    /** 校验轮询间隔为正且有效期能覆盖一次正常刷新。 */
    @PostConstruct
    public void validate() {
        if (retryInterval == null || retryInterval.toMillis() < 1 || refreshInterval == null
            || refreshInterval.compareTo(retryInterval) < 0 || maxAge == null
            || maxAge.compareTo(refreshInterval) <= 0) {
            throw new IllegalArgumentException("无效的 Steam 商店价格刷新或保留间隔");
        }
    }
}
