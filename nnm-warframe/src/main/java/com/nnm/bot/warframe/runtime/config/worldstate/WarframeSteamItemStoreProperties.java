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
    /** 启用启动采集和每小时 Steam 报价刷新。 */
    private boolean enabled = true;
    /** 报价保留两小时，以覆盖一次刷新失败。 */
    private Duration maxAge = Duration.ofHours(2);

    /** 校验报价有效期。 */
    @PostConstruct
    public void validate() {
        if (maxAge == null || maxAge.isZero() || maxAge.isNegative()) {
            throw new IllegalArgumentException("无效的 Steam 商店价格刷新或保留间隔");
        }
    }
}
