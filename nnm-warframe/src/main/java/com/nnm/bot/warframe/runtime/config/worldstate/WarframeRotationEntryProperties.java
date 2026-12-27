package com.nnm.bot.warframe.runtime.config.worldstate;

import jakarta.annotation.PostConstruct;
import java.time.Duration;
import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/** 普通群命令和受托命令共用的补录待确认窗口。 */
@Getter
@Setter
@Component
@ConfigurationProperties(prefix = "warframe.rotation-entry")
public class WarframeRotationEntryProperties {
    /** 只缓存待确认的候选键，最多同时保留的申请数量。 */
    private int capacity = 256;
    /** 从生成预览起算，默认两分钟。 */
    private Duration confirmationTtl = Duration.ofMinutes(2);

    /** 防止配置错误导致申请长期有效。 */
    @PostConstruct
    void validate() {
        if (capacity < 1 || confirmationTtl == null || confirmationTtl.toSeconds() < 1
            || confirmationTtl.compareTo(Duration.ofMinutes(10)) > 0)
            throw new IllegalArgumentException("请检查 warframe.rotation-entry 的容量和确认时限");
    }
}
