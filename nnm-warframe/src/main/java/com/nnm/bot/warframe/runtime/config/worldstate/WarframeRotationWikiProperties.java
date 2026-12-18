package com.nnm.bot.warframe.runtime.config.worldstate;

import jakarta.annotation.PostConstruct;
import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;

/** 轮换仓库配置。GitHub API、CDN 顺序和网络预算沿用数据源公共设置。 */
@Getter
@Setter
@ConfigurationProperties(prefix = "warframe.pull.rotation-wiki")
public class WarframeRotationWikiProperties {
    /** 关闭后仅使用人工确认。 */
    private boolean enabled = true;
    /** 独立发布轮换数据的公开仓库，格式为所有者/仓库。 */
    private String repository = "RC31RC/warframe-wiki-rotation-nnm";

    /** 限制仓库请求路径。 */
    @PostConstruct
    void validate() {
        if (repository == null || !repository.matches("[\\w-]+/[\\w-]+"))
            throw new IllegalArgumentException("Invalid warframe.pull.rotation-wiki configuration");
    }
}
