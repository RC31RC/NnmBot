package com.nnm.bot.core.group.config;

import jakarta.annotation.PostConstruct;
import java.net.URI;
import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/** 签到插画来源及单实例内存预算，网络超时沿用统一 HTTP 客户端。 */
@Component
@ConfigurationProperties("nnm.sign-in")
@Getter
@Setter
public class SignInProperties {
    /** 关闭后仅用内置徽章。 */
    private boolean enabled = true;
    /** 兼容 Lolicon v2 的 HTTPS 服务。 */
    private URI endpoint = URI.create("https://api.lolicon.app/setu/v2");
    /** 每个实例最多保存的作品数。 */
    private int capacity = 8;
    /** 每张 JPEG 下载上限，单位字节。 */
    private int maxImageBytes = 1_572_864;
    /** 已下载作品去重窗口，仅保存 PID 和文件指纹。 */
    private int recentArtworkCapacity = 128;
    /** 仅保存最近活跃用户的轮换记录，不持久化身份。 */
    private int historyCapacity = 2048;

    /** 校验图片池上限，Base64 后最多约占 32 MiB。 */
    @PostConstruct
    void validate() {
        if (endpoint == null || !"https".equalsIgnoreCase(endpoint.getScheme()) || endpoint.getHost() == null
            || endpoint.getQuery() != null || endpoint.getFragment() != null || capacity < 2 || capacity > 16
            || maxImageBytes < 1 || (long)capacity * maxImageBytes > 24L * 1024 * 1024
            || recentArtworkCapacity < capacity || recentArtworkCapacity > 10000 || historyCapacity < 1
            || historyCapacity > 10000) {
            throw new IllegalArgumentException("签到图片来源或缓存容量无效");
        }
    }
}
