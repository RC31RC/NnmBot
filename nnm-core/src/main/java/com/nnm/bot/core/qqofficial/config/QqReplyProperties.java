package com.nnm.bot.core.qqofficial.config;

import jakarta.annotation.PostConstruct;
import java.time.Duration;
import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;

/** QQ 官方被动回复窗口与共享额度账本。 */
@Getter
@Setter
@ConfigurationProperties(prefix = "nnm.bot.channels.qq.reply")
public class QqReplyProperties {
    /** 为网络耗时预留的安全余量；不延长平台规定的回复窗口。 */
    private Duration safetyMargin = Duration.ofSeconds(5);
    /** 窗口结束后继续保留账本，避免延迟重复事件重置额度。 */
    private Duration ledgerRetention = Duration.ofHours(24);
    /** QQ 官方 C2C 被动回复的协议上限；这里只允许降低安全额度。 */
    private int c2cReplyLimit = 4;
    /** QQ 官方群聊被动回复的协议上限；这里只允许降低安全额度。 */
    private int groupReplyLimit = 5;

    /**
     * 校验被动回复额度、窗口余量和账本保留时间。
     *
     * @throws IllegalArgumentException 超出项目接受的回复预算范围时抛出
     */
    @PostConstruct
    public void validate() {
        if (safetyMargin == null || safetyMargin.isNegative() || safetyMargin.compareTo(Duration.ofMinutes(1)) >= 0
            || ledgerRetention == null || ledgerRetention.compareTo(Duration.ofHours(1)) < 0 || c2cReplyLimit < 1
            || c2cReplyLimit > 4 || groupReplyLimit < 1 || groupReplyLimit > 5) {
            throw new IllegalArgumentException("Invalid nnm.bot.channels.qq.reply reply window, retention, or quota");
        }
    }
}
