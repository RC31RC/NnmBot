package com.nnm.bot.admin.config.properties;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

/** 管理端刷新会话从登录时开始计时，轮换令牌不延长截止时间。 */
@ConfigurationProperties(prefix = "nnm.admin.session")
public record AdminSessionProperties(Duration refreshLifetime, Duration rememberLifetime) {
    /** 登录期限必须为正，记住我的有效期不得比普通登录短。 */
    public AdminSessionProperties {
        if (refreshLifetime == null || refreshLifetime.toSeconds() < 1 || rememberLifetime == null
            || rememberLifetime.compareTo(refreshLifetime) < 0)
            throw new IllegalArgumentException("Invalid nnm.admin.session lifetimes");
    }
}
