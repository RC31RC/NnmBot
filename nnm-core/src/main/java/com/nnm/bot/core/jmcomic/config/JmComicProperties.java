package com.nnm.bot.core.jmcomic.config;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.util.StrUtil;

import jakarta.annotation.PostConstruct;
import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.regex.Pattern;

/**
 * JMComic 下载和 PDF 压缩限制。
 */
@Getter
@Setter
@ConfigurationProperties(prefix = "nnm.jmcomic")
public class JmComicProperties {
    private static final Pattern APP_VERSION = Pattern.compile("[0-9]{1,5}(?:[.][0-9]{1,5}){2}");

    /** 集群清理使用统一上限，允许节点滚动切换较短的索引保留期。 */
    public static final Duration MAX_ARTIFACT_RETENTION = Duration.ofHours(1);

    /** 是否允许执行 JM 下载任务。 */
    private boolean enabled = true;
    /** 项目工作目录下的 JM 临时下载目录。 */
    private Path temporaryDirectory = Path.of(System.getProperty("user.dir"), "data", "jmcomic");
    /** 元数据请求超时。 */
    private Duration requestTimeout = Duration.ofSeconds(30);
    /** JVM 章节详情缓存的容量，按章节计数。 */
    private int chapterMetadataCapacity = 4096;
    /** JVM 章节详情缓存的有效期。 */
    private Duration chapterMetadataRetention = Duration.ofMinutes(15);
    /** 整本文件下载超时。 */
    private Duration wholeFileTimeout = Duration.ofMinutes(10);
    /** 单张阅读图片的请求时限，默认 45 秒。 */
    private Duration pageTimeout = Duration.ofSeconds(45);
    /** 单页网络中断或服务器暂时故障时的总尝试次数，默认 2，最多 3。 */
    private int pageAttempts = 2;
    /** JM 移动端账号，用于访问需要登录的整包下载接口。 */
    private String username;
    /** 可选 JM 密码，只允许通过外部配置注入。 */
    private String password;
    /** 整包与单章逐页下载共享线程总数，默认 4，最多 8。 */
    private int downloadThreads = 4;
    /** 同一 JVM 允许同时处理的漫画任务数。 */
    private int maxConcurrentTasks = 2;
    /** 本节点等待下载许可及同专辑等待集群处理的最长时间，默认 45 秒。 */
    private Duration downloadWaitTimeout = Duration.ofSeconds(45);
    /** 启用 Redis 索引与 MinIO 文件 短期复用。 */
    private boolean artifactCacheEnabled = true;
    /** 集群文件索引的保留时间，默认 15 分钟，最长 1 小时。 */
    private Duration artifactRetention = Duration.ofMinutes(15);
    /** 单个章节可处理的最大页数，整部 ZIP 的累计页数不受此值限制。 */
    private int maxChapterPages = 300;
    /** 单次任务包含整包、逐页和重试在内的累计字节数上限。 */
    private long maxDownloadBytes = 300L * 1024 * 1024;
    /** 最终 PDF 最大字节数。 */
    private long maxPdfBytes = 100L * 1024 * 1024;
    /** 单张图片允许的最大像素数。 */
    private long maxImagePixels = 40_000_000L;
    /** PDF 中图片压缩后的最大宽度。 */
    private int maxImageWidth = 1600;
    /** JPEG 压缩质量。 */
    private float jpegQuality = 0.72F;
    /** 移动端发布源中的可用镜像，按顺序尝试，可通过配置覆盖。 */
    private List<String> apiDomains = List.of("www.cdnbtd.cc", "www.cdnutc.cc", "www.cdngwc.net", "www.cdngwc.club");
    /** 移动端域名发布源，设为空列表时仅探测配置的镜像。 */
    private List<String> apiDiscoveryUrls =
        List.of("https://rup4a04-c01.tos-ap-southeast-1.bytepluses.com/newsvr-2025.txt",
            "https://rup4a04-c02.tos-cn-hongkong.bytepluses.com/newsvr-2025.txt");
    /** 网页目录、搜索与分类使用的镜像，可由部署配置覆盖。 */
    private List<String> webDomains = List.of("18comic.vip", "18comic.org");
    /** 镜像发布源读取及单个匿名探活的超时。 */
    private Duration mirrorProbeTimeout = Duration.ofSeconds(3);
    /** 启动及探活失败时的最低移动端登录版本，运行期间仅允许升级。 */
    private String appVersion = "2.1.15";
    /** 可选 HTTP 代理主机。 */
    private String proxyHost;
    /** 可选 HTTP 代理端口。 */
    private Integer proxyPort;

    /**
     * 设置用户名。
     *
     * @param username 用户名
     */
    public void setUsername(String username) {
        this.username = StrUtil.trimToNull(username);
    }

    /**
     * 设置密码。
     *
     * @param password 密码
     */
    public void setPassword(String password) {
        this.password = StrUtil.isEmpty(password) ? null : password;
    }

    /**
     * 设置API{@code Domains}。
     *
     * @param apiDomains API{@code Domains}
     */
    public void setApiDomains(List<String> apiDomains) {
        this.apiDomains = CollUtil.isEmpty(apiDomains) ? List.of()
            : apiDomains.stream().filter(StrUtil::isNotBlank).map(StrUtil::trim).toList();
    }

    /**
     * 设置{@code ProxyHost}。
     *
     * @param proxyHost {@code proxyHost}
     */
    public void setProxyHost(String proxyHost) {
        this.proxyHost = StrUtil.trimToNull(proxyHost);
    }

    /** 只接受有界的三段数字版本，避免把上游任意文本写入请求头。 */
    public static boolean isValidAppVersion(String version) {
        return version != null && APP_VERSION.matcher(version).matches();
    }

    /** 校验JM的约束，并拒绝不合法的输入或配置。 */
    @PostConstruct
    void validate() {
        if (ObjUtil.isNull(this.temporaryDirectory)) {
            throw new IllegalStateException("nnm.jmcomic.temporary-directory must be configured");
        }
        if (ObjUtil.isNull(this.requestTimeout) || this.requestTimeout.isNegative() || this.requestTimeout.isZero()) {
            throw new IllegalStateException("nnm.jmcomic.request-timeout must be positive");
        }
        if (ObjUtil.isNull(this.wholeFileTimeout) || this.wholeFileTimeout.isNegative()
            || this.wholeFileTimeout.isZero()) {
            throw new IllegalStateException("nnm.jmcomic.whole-file-timeout must be positive");
        }
        if (pageTimeout == null || pageTimeout.toMillis() < 1 || pageAttempts < 1 || pageAttempts > 3) {
            throw new IllegalStateException("nnm.jmcomic 单页超时必须为正数，尝试次数须在 1 到 3 之间");
        }
        if (downloadThreads < 1 || downloadThreads > 8 || maxConcurrentTasks < 1 || maxConcurrentTasks > 8) {
            throw new IllegalStateException("nnm.jmcomic concurrency settings are invalid");
        }
        if (chapterMetadataCapacity < 1 || chapterMetadataRetention == null
            || chapterMetadataRetention.toMillis() < 1) {
            throw new IllegalStateException("nnm.jmcomic chapter metadata cache settings must be positive");
        }
        if (downloadWaitTimeout == null || downloadWaitTimeout.toMillis() < 1 || artifactRetention == null
            || artifactRetention.toSeconds() < 1 || artifactRetention.compareTo(MAX_ARTIFACT_RETENTION) > 0) {
            throw new IllegalStateException("nnm.jmcomic 下载等待须为正数，产物保留时间须在 1 秒到 1 小时之间");
        }
        if (this.maxChapterPages <= 0 || this.maxDownloadBytes <= 0 || this.maxPdfBytes <= 0 || this.maxImagePixels <= 0
            || this.maxImageWidth <= 0) {
            throw new IllegalStateException("nnm.jmcomic resource limits must be positive");
        }
        if (this.jpegQuality <= 0 || this.jpegQuality > 1) {
            throw new IllegalStateException("nnm.jmcomic.jpeg-quality must be in (0, 1]");
        }
        if (StrUtil.isBlank(this.proxyHost) != ObjUtil.isNull(this.proxyPort)) {
            throw new IllegalStateException("nnm.jmcomic proxy-host and proxy-port must be configured together");
        }
        if (ObjUtil.isNotNull(this.proxyPort) && (this.proxyPort <= 0 || this.proxyPort > 65535)) {
            throw new IllegalStateException("nnm.jmcomic.proxy-port is invalid");
        }
        if (mirrorProbeTimeout == null || mirrorProbeTimeout.toMillis() < 1) {
            throw new IllegalStateException("nnm.jmcomic mirror probe timeout must be positive");
        }
        if (enabled && (CollUtil.isEmpty(apiDomains) || !isValidAppVersion(appVersion))) {
            throw new IllegalStateException("nnm.jmcomic requires API domains and an app version");
        }
        if (StrUtil.isBlank(this.username) != StrUtil.isBlank(this.password)) {
            throw new IllegalStateException("nnm.jmcomic username and password must be configured together");
        }
    }
}
