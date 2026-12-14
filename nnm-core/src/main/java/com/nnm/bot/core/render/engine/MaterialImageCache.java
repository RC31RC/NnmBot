package com.nnm.bot.core.render.engine;

import com.nnm.bot.core.metrics.BotMetrics;
import io.micrometer.core.instrument.MeterRegistry;
import com.nnm.bot.core.plugin.constant.CommandTemplateConstants;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.PlaywrightException;
import com.microsoft.playwright.Response;
import com.microsoft.playwright.Route;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.net.URLConnection;
import java.time.Duration;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** 复用已解码的公共素材。只同步内存读写，网络和解码不占缓存锁。 */
final class MaterialImageCache {
    private static final Pattern MAX_AGE = Pattern.compile("(?:^|,)\\s*max-age\\s*=\\s*(\\d{1,10})");
    private static final Pattern LOOPBACK_TEMPLATE_ASSET = Pattern.compile(
        "http://(?:localhost|127\\.0\\.0\\.1)(?::[0-9]+)?" + CommandTemplateConstants.PUBLIC_ASSET_URI_PATTERN);
    private static final int MAX_ENTRY_BYTES = 512 * 1024;
    private final LinkedHashMap<String, CachedImage> images = new LinkedHashMap<>(32, .75F, true);
    private final int capacityBytes;
    private final long ttlNanos;
    private int sizeBytes;

    /**
     * 初始化材料图像缓存持有的状态与依赖。
     *
     * @param capacityBytes 容量字节
     * @param ttl 写入后的保留时长
     */
    MaterialImageCache(int capacityBytes, Duration ttl) {
        this.capacityBytes = capacityBytes;
        this.ttlNanos = ttl.toNanos();
    }

    /**
     * 返回{@code attach}。
     *
     * @param page 页面
     * @return 页面资源
     */
    PageAssets attach(Page page, MeterRegistry metrics) {
        Map<String, Response> received = new HashMap<>();
        if (capacityBytes > 0) {
            page.route("**/*", route -> {
                if (!"image".equals(route.request().resourceType())) {
                    route.resume();
                    return;
                }
                CachedImage cached = get(route.request().url());
                BotMetrics.event(metrics, cached == null ? "asset.miss" : "asset.hit");
                if (cached == null)
                    route.resume();
                else
                    route.fulfill(
                        new Route.FulfillOptions().setContentType(cached.contentType())
                            .setHeaders(cached.publicCors()
                                ? Map.of("Access-Control-Allow-Origin", "*") : Map.of())
                            .setBodyBytes(cached.body()));
            });
            page.onResponse(response -> {
                if (response.ok() && "image".equals(response.request().resourceType())
                    && (response.url().startsWith("https://") || LOOPBACK_TEMPLATE_ASSET.matcher(response.url()).matches()))
                    received.put(response.url(), response);
            });
        }
        return new PageAssets(received);
    }

    /**
     * 返回读取。
     *
     * @param url URL
     * @return 匹配或构造出的结果，无法取得时返回 null
     */
    private synchronized CachedImage get(String url) {
        CachedImage image = images.get(url);
        if (image != null && System.nanoTime() - image.expires() >= 0) {
            images.remove(url);
            sizeBytes -= image.body().length;
            return null;
        }
        return image;
    }

    /**
     * 处理{@code put}相关状态。
     *
     * @param url URL
     * @param contentType 内容类型
     * @param body 正文
     * @param maxAge 最长有效期
     */
    private synchronized void put(String url, String contentType, byte[] body, long maxAge, boolean publicCors) {
        if (body.length == 0 || body.length > Math.min(capacityBytes, MAX_ENTRY_BYTES))
            return;
        // 并行页面可能同时加载同一资源，较晚返回的副本不重置已有条目的有效期。
        if (get(url) != null)
            return;
        images.put(url, new CachedImage(body, contentType, System.nanoTime() + maxAge, publicCors));
        sizeBytes += body.length;
        while (sizeBytes > capacityBytes)
            sizeBytes -= images.pollFirstEntry().getValue().body().length;
    }

    /** 只在浏览器解码成功后读取有明确长度且允许共享的素材响应。 */
    final class PageAssets {
        private final Map<String, Response> received;

        /**
         * 初始化页面资源持有的状态与依赖。
         *
         * @param received 接收时间
         */
        private PageAssets(Map<String, Response> received) {
            this.received = received;
        }

        /**
         * 处理{@code remember}相关状态。
         *
         * @param loaded 已加载的
         */
        void remember(List<?> loaded) {
            for (Object source : loaded) {
                Response response = received.remove(source);
                if (response == null || get(response.url()) != null)
                    continue;
                Map<String, String> headers = response.headers();
                String control = headers.getOrDefault("cache-control", "").toLowerCase(Locale.ROOT);
                String length = headers.getOrDefault("content-length", "");
                Matcher cacheAge = MAX_AGE.matcher(control);
                long maxAge = ttlNanos;
                if (cacheAge.find()) {
                    // 共享 CDN 返回的 Age 已消耗部分有效期，不能重新从完整 max-age 计时。
                    String age = headers.getOrDefault("age", "0");
                    if (!age.matches("[0-9]{1,10}"))
                        continue;
                    long remaining = Long.parseLong(cacheAge.group(1)) - Long.parseLong(age);
                    if (remaining <= 0)
                        continue;
                    maxAge = Math.min(maxAge, TimeUnit.SECONDS.toNanos(remaining));
                }
                if (maxAge == 0 || !control.contains("public") || headers.containsKey("set-cookie")
                    || control.contains("no-cache") || control.contains("no-store") || control.contains("private")
                    || !length.matches("[0-9]{1,8}") || Integer.parseInt(length) > MAX_ENTRY_BYTES)
                    continue;
                try {
                    byte[] body = response.body();
                    String type = headers.getOrDefault("content-type", "");
                    // 有些官方 CDN 响应没有类型头，仅在浏览器已解码且格式可确认时保存位图。
                    if (!type.startsWith("image/"))
                        type = URLConnection.guessContentTypeFromStream(new ByteArrayInputStream(body));
                    if (type != null && type.startsWith("image/"))
                        put(response.url(), type, body, maxAge, "*".equals(headers.get("access-control-allow-origin")));
                } catch (PlaywrightException | IOException ignored) {
                    // 浏览器有时已清掉响应体。当前页面已经解码，可继续截图。
                }
            }
        }
    }

    private record CachedImage(byte[] body, String contentType, long expires, boolean publicCors) {
    }
}
