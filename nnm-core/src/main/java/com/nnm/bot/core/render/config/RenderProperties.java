package com.nnm.bot.core.render.config;

import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.text.CharSequenceUtil;

import com.nnm.bot.core.render.constant.RenderEngineType;
import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.net.URI;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

/** 渲染引擎及资源上限配置。 */
@ConfigurationProperties(prefix = "nnm.system.render")
public class RenderProperties {

    /** 默认渲染引擎选择策略。 */
    private RenderEngineType engine = RenderEngineType.AUTO;
    /** 渲染已发布模板位图使用的应用源地址，默认指向本地后端。 */
    @Getter
    @Setter
    private URI templateAssetOrigin = URI.create("http://localhost:8080");
    /** Playwright 浏览器启动选项。 */
    private final Playwright playwright = new Playwright();
    /** 可用于 CJK 字符的字体文件。 */
    private final Fonts fonts = new Fonts();
    /** 输入、输出与像素数量限制。 */
    private final Limits limits = new Limits();

    /**
     * 读取上限。
     *
     * @return 上限
     */
    public Limits getLimits() {
        return limits;
    }

    /**
     * 读取引擎。
     *
     * @return 渲染引擎类型
     */
    public RenderEngineType getEngine() {
        return engine;
    }

    /**
     * 更新引擎。
     *
     * @param renderEngineType 渲染引擎类型
     */
    public void setEngine(RenderEngineType renderEngineType) {
        this.engine = renderEngineType;
    }

    /**
     * 读取Playwright。
     *
     * @return Playwright
     */
    public Playwright getPlaywright() {
        return playwright;
    }

    /**
     * 读取字体集合。
     *
     * @return 字体集合
     */
    public Fonts getFonts() {
        return fonts;
    }

    /**
     * 校验配置值，避免无效限制在首次渲染时才暴露。
     *
     * @throws IllegalArgumentException 配置缺失或限制不为正数时
     */
    void validate() {
        if (ObjUtil.isNull(engine)) {
            throw new IllegalArgumentException("nnm.system.render.engine must be configured");
        }
        validateTemplateAssetOrigin();
        if (ObjUtil.isNull(playwright.chromiumArgs)) {
            throw new IllegalArgumentException("nnm.system.render.playwright.chromium-args must not be null");
        }
        if (playwright.chromiumArgs.stream().anyMatch(argument -> CharSequenceUtil.isBlank(argument))) {
            throw new IllegalArgumentException(
                "nnm.system.render.playwright.chromium-args must not contain blank values");
        }
        if (ObjUtil.isNull(fonts.paths) || fonts.paths.stream().anyMatch(CharSequenceUtil::isBlank)) {
            throw new IllegalArgumentException("nnm.system.render.fonts.paths must not contain blank values");
        }
        if (limits.maxInputBytes < 1 || limits.maxImagePixels < 1 || limits.maxResultBytes < 1
            || playwright.assetTimeout == null || playwright.assetTimeout.toMillis() < 1
            || playwright.templateArtTimeout == null || playwright.templateArtTimeout.toMillis() < 1
            || playwright.assetJoinTimeout == null || playwright.assetJoinTimeout.isNegative()
            || playwright.assetCacheTtl == null || playwright.assetCacheTtl.toMillis() < 1
            || playwright.assetCacheDirectory == null || playwright.assetCacheDirectory.toString().isBlank()
            || playwright.maxDiskAssetCacheBytes < 0 || playwright.workers < 1 || playwright.workers > 32
            || playwright.maxAssetCacheBytes < 0) {
            throw new IllegalArgumentException("Invalid render resource limits");
        }
    }

    /** 接受纯 HTTPS 源地址，开发环境可使用回环 HTTP。 */
    private void validateTemplateAssetOrigin() {
        String host = templateAssetOrigin == null ? null : templateAssetOrigin.getHost();
        if (host == null || templateAssetOrigin.getUserInfo() != null || templateAssetOrigin.getQuery() != null
            || templateAssetOrigin.getFragment() != null
            || !(templateAssetOrigin.getPath().isEmpty() || "/".equals(templateAssetOrigin.getPath()))
            || !("https".equals(templateAssetOrigin.getScheme()) || "http".equals(templateAssetOrigin.getScheme())
                && ("localhost".equals(host) || "127.0.0.1".equals(host)))) {
            throw new IllegalArgumentException(
                "nnm.system.render.template-asset-origin must be an HTTPS origin or a loopback HTTP origin");
        }
    }

    /** 单次渲染允许消耗的输入与输出资源上限。 */
    @Getter
    @Setter
    public static class Limits {
        /** 模板及变量序列化结果的最大字节数。 */
        private int maxInputBytes = 2 * 1024 * 1024;
        /** 输出位图的最大像素数。 */
        private long maxImagePixels = 8_000_000;
        /** 单张输出图片的字节上限。 */
        private int maxResultBytes = 8 * 1024 * 1024;
    }

    /** Chromium 启动参数。 */
    @Getter
    @Setter
    public static class Playwright {
        /** 按可用处理器和 JVM 最大堆估算截图并行度，显式配置允许 1 到 32。 */
        private int workers =
            recommendedWorkers(Runtime.getRuntime().availableProcessors(), Runtime.getRuntime().maxMemory());

        /** 每四个可用处理器、每 2 GiB 最大堆增加一个槽位，自动最多六个，浏览器按需启动。 */
        public static int recommendedWorkers(int processors, long heapBytes) {
            return 1 + (int)Math.min(5L, Math.min(processors / 4, heapBytes / (2L << 30)));
        }

        /** 多工作实例预算下，在应用就绪后异步启动首个浏览器。 */
        private boolean warmup = true;

        /** 传给 Chromium 的命令行参数。 */
        private List<String> chromiumArgs = new ArrayList<>(List.of("--no-sandbox", "--disable-gpu"));

        /** 每张模板并行等待字体和图片解码的总上限，默认 12 秒。 */
        private Duration assetTimeout = Duration.ofSeconds(12);
        /** 标题徽记和水印单独等待的上限，默认 1 秒，可在正文图片加载期间继续解码。 */
        private Duration templateArtTimeout = Duration.ofSeconds(1);
        /** 每页等待其他渲染实例回源的累计上限，0 表示不等待。 */
        private Duration assetJoinTimeout = Duration.ofMillis(350);
        /** 公共图标缓存上限，默认 7 天，仍受响应剩余有效期和字节预算限制。 */
        private Duration assetCacheTtl = Duration.ofDays(7);
        /** 每个实例使用独立的本地公共图片目录。 */
        private Path assetCacheDirectory = Path.of("data", "render-assets");
        /** 磁盘预算默认 128 MiB，0 仅关闭持久化。 */
        private long maxDiskAssetCacheBytes = 128L * 1024 * 1024;
        /** 公共素材缓存的最大总字节数，0 表示禁用，默认 16 MiB。 */
        private int maxAssetCacheBytes = 16 * 1024 * 1024;
    }

    /** 系统中可选的字体文件路径。 */
    public static class Fonts {

        /** 按平台提供的候选字体路径。 */
        private List<String> paths = defaultPaths();

        /**
         * 读取{@code paths}。
         *
         * @return 匹配到的字符串列表
         */
        public List<String> getPaths() {
            return paths;
        }

        /**
         * 更新{@code paths}。
         *
         * @param paths {@code paths}
         */
        public void setPaths(List<String> paths) {
            this.paths = paths;
        }

        /** 返回跨 Windows、macOS 与 Linux 的常见 CJK 字体候选路径。 */
        private static List<String> defaultPaths() {
            String windowsDirectory = System.getenv().getOrDefault("WINDIR", "C:/Windows");
            return new ArrayList<>(
                List.of(windowsDirectory + "/Fonts/simhei.ttf", windowsDirectory + "/Fonts/simsunb.ttf",
                    windowsDirectory + "/Fonts/NotoSansSC-VF.ttf", windowsDirectory + "/Fonts/msyh.ttc",
                    "/System/Library/Fonts/PingFang.ttc", "/System/Library/Fonts/STHeiti Light.ttc",
                    "/Library/Fonts/Arial Unicode.ttf", "/usr/share/fonts/opentype/noto/NotoSansCJK-Regular.ttc",
                    "/usr/share/fonts/truetype/noto/NotoSansCJK-Regular.ttc",
                    "/usr/share/fonts/truetype/wqy/wqy-zenhei.ttc"));
        }
    }
}
