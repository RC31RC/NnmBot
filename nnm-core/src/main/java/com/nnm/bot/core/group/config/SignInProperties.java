package com.nnm.bot.core.group.config;

import jakarta.annotation.PostConstruct;
import java.net.URI;
import java.time.Duration;
import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/** 签到插画来源及单实例内存预算，单次下载与业务 HTTP 分开计时。 */
@Component
@ConfigurationProperties("nnm.sign-in")
@Getter
@Setter
public class SignInProperties {
    /** 关闭后仅用内置徽章。 */
    private boolean enabled = true;
    /** 兼容 Lolicon v2 的 HTTPS 服务。 */
    private URI endpoint = URI.create("https://api.lolicon.app/setu/v2");
    /** 目录查询的单次读取时限，默认 5 秒。 */
    private Duration catalogReadTimeout = Duration.ofSeconds(5);
    /** 单张 JPEG 的完整读取时限，默认 30 秒，包含等待响应头和接收正文。 */
    private Duration imageReadTimeout = Duration.ofSeconds(30);
    /** 每批最多补试的图片数，每张最多重试一次。设为 0 时只尝试新候选。 */
    private int maxRetriesPerBatch = 2;
    /** 还有图片可发时，连续补充失败的最长退避时间。 */
    private Duration maxBackoff = Duration.ofMinutes(15);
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
        if (invalidTimeout(catalogReadTimeout) || invalidTimeout(imageReadTimeout) || maxRetriesPerBatch < 0
            || maxRetriesPerBatch > 16 || maxBackoff == null || maxBackoff.compareTo(Duration.ofMinutes(1)) < 0
            || maxBackoff.compareTo(Duration.ofHours(1)) > 0 || endpoint == null
            || !"https".equalsIgnoreCase(endpoint.getScheme()) || endpoint.getHost() == null
            || endpoint.getQuery() != null || endpoint.getFragment() != null || capacity < 2 || capacity > 16
            || maxImageBytes < 1 || (long)capacity * maxImageBytes > 24L * 1024 * 1024
            || recentArtworkCapacity < capacity || recentArtworkCapacity > 10000 || historyCapacity < 1
            || historyCapacity > 10000) {
            throw new IllegalArgumentException("签到图片来源或缓存容量无效");
        }
    }

    /** 限制单次等待时间，防止两个后台下载槽位被无限占用。 */
    private static boolean invalidTimeout(Duration timeout) {
        return timeout == null || timeout.compareTo(Duration.ofMillis(1)) < 0
            || timeout.compareTo(Duration.ofSeconds(30)) > 0;
    }
}
