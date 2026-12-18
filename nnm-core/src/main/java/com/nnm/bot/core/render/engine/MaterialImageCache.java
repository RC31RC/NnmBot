package com.nnm.bot.core.render.engine;

import com.nnm.bot.core.render.config.RenderProperties;
import com.nnm.bot.core.metrics.BotMetrics;
import io.micrometer.core.instrument.MeterRegistry;
import com.nnm.bot.core.resource.constant.TemplateAssetConstants;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.PlaywrightException;
import com.microsoft.playwright.Request;
import com.microsoft.playwright.Response;
import com.microsoft.playwright.Route;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.net.URLConnection;
import java.time.Clock;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** 复用已解码的公共素材。只同步内存读写，网络和解码不占缓存锁。 */
final class MaterialImageCache {
    /** 资源名带内容摘要且无查询参数，仍需响应显式提供有效期。 */
    private static final Pattern VERSIONED_IMAGE = Pattern.compile(
        "https://[^/?#@]+/[^?#]*[.][0-9a-f]{32,64}[.](?:webp|png|jpg|jpeg)");
    private static final Pattern MAX_AGE = Pattern.compile("(?:^|,)\\s*max-age\\s*=\\s*(\\d{1,10})");
    private static final Pattern LOOPBACK_TEMPLATE_ASSET = Pattern.compile(
        "http://(?:localhost|127\\.0\\.0\\.1)(?::[0-9]+)?" + TemplateAssetConstants.PUBLIC_ASSET_URI_PATTERN);
    private static final Set<String> CORS_HEADERS =
        Set.of("origin", "access-control-request-method", "access-control-request-headers");
    static final int MAX_ENTRY_BYTES = 512 * 1024;
    private final LinkedHashMap<String, CachedImage> images = new LinkedHashMap<>(32, .75F, true);
    private final int capacityBytes;
    private final long ttlMillis;
    private final MaterialImageStore store;
    private int sizeBytes;

    /** 同一引擎的工作实例共享内存和磁盘预算。 */
    MaterialImageCache(RenderProperties.Playwright settings) {
        capacityBytes = settings.getMaxAssetCacheBytes();
        ttlMillis = settings.getAssetCacheTtl().toMillis();
        store = new MaterialImageStore(settings.getAssetCacheDirectory(), settings.getMaxDiskAssetCacheBytes(),
            ttlMillis, Clock.systemUTC());
    }

    /** 路由只复用已完成解码的公共素材。 */
    PageAssets attach(Page page, MeterRegistry meterRegistry) {
        Map<String, Response> received = new HashMap<>();
        if (capacityBytes > 0) {
            page.route("**/*", route -> {
                if (!"image".equals(route.request().resourceType())) {
                    route.resume();
                    return;
                }
                String url = cacheKey(route.request());
                CachedImage cached = get(url);
                if (cached == null) {
                    cached = store.read(url);
                    if (cached != null) {
                        cacheInMemory(url, cached);
                        BotMetrics.event(meterRegistry, "asset.disk.hit");
                    }
                }
                BotMetrics.event(meterRegistry, cached == null ? "asset.miss" : "asset.hit");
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

    /** 按地址和浏览器接受的图片格式分开缓存，响应体已由 Chromium 解压。 */
    private static String cacheKey(Request request) {
        Map<String, String> headers = request.headers();
        String key = request.url() + "\n" + headers.getOrDefault("accept", "");
        if (!LOOPBACK_TEMPLATE_ASSET.matcher(request.url()).matches())
            return key;
        return key + "\n" + headers.getOrDefault("origin", "") + "\n"
            + headers.getOrDefault("access-control-request-method", "") + "\n"
            + headers.getOrDefault("access-control-request-headers", "");
    }

    /** 仅复用缓存键已覆盖的变体，压缩编码在读取响应体时已解除。 */
    private static boolean supportsVary(String url, String vary) {
        for (String header : vary.toLowerCase(Locale.ROOT).split(",")) {
            String field = header.trim();
            if (field.isEmpty() || field.equals("accept") || field.equals("accept-encoding"))
                continue;
            if (!CORS_HEADERS.contains(field) || !LOOPBACK_TEMPLATE_ASSET.matcher(url).matches())
                return false;
        }
        return true;
    }

    /** 读取时移除过期内存项。 */
    private synchronized CachedImage get(String url) {
        CachedImage image = images.get(url);
        if (image != null && System.currentTimeMillis() >= image.expires()) {
            images.remove(url);
            sizeBytes -= image.body().length;
            return null;
        }
        return image;
    }

    /** 同一素材并发到达时只写入一次。磁盘读写不占用内存缓存锁。 */
    private synchronized boolean cacheInMemory(String url, CachedImage image) {
        int length = image.body().length;
        if (length == 0 || length > Math.min(capacityBytes, MAX_ENTRY_BYTES) || get(url) != null)
            return false;
        images.put(url, image);
        sizeBytes += length;
        while (sizeBytes > capacityBytes)
            sizeBytes -= images.pollFirstEntry().getValue().body().length;
        return true;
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
                if (response == null)
                    continue;
                String key = cacheKey(response.request());
                if (get(key) != null)
                    continue;
                Map<String, String> headers = response.allHeaders();
                String control = headers.getOrDefault("cache-control", "").toLowerCase(Locale.ROOT);
                String length = headers.getOrDefault("content-length", "");
                Matcher cacheAge = MAX_AGE.matcher(control);
                long maxAge = ttlMillis;
                boolean explicitAge = cacheAge.find();
                if (explicitAge) {
                    // 共享 CDN 返回的 Age 已消耗部分有效期，不能重新从完整 max-age 计时。
                    String age = headers.getOrDefault("age", "0");
                    if (!age.matches("[0-9]{1,10}"))
                        continue;
                    long remaining = Long.parseLong(cacheAge.group(1)) - Long.parseLong(age);
                    if (remaining <= 0)
                        continue;
                    maxAge = Math.min(maxAge, TimeUnit.SECONDS.toMillis(remaining));
                }
                boolean versioned = explicitAge && VERSIONED_IMAGE.matcher(response.url()).matches()
                    && !response.request().allHeaders().containsKey("authorization")
                    && !response.request().allHeaders().containsKey("cookie");
                String vary = headers.getOrDefault("vary", "");
                if (!supportsVary(response.url(), vary))
                    continue;
                if (maxAge == 0 || (!control.contains("public") && !versioned) || headers.containsKey("set-cookie")
                    || control.contains("no-cache") || control.contains("no-store") || control.contains("private")
                    || !length.matches("[0-9]{1,8}") || Integer.parseInt(length) > MAX_ENTRY_BYTES)
                    continue;
                try {
                    byte[] body = response.body();
                    String type = headers.getOrDefault("content-type", "");
                    // 有些官方 CDN 响应没有类型头，仅在浏览器已解码且格式可确认时保存位图。
                    if (!type.startsWith("image/"))
                        type = URLConnection.guessContentTypeFromStream(new ByteArrayInputStream(body));
                    if (type != null && type.startsWith("image/")) {
                        CachedImage image = new CachedImage(body, type, System.currentTimeMillis() + maxAge,
                            "*".equals(headers.get("access-control-allow-origin")));
                        if (cacheInMemory(key, image))
                            store.write(key, image);
                    }
                } catch (PlaywrightException | IOException ignored) {
                    // 浏览器有时已清掉响应体。当前页面已经解码，可继续截图。
                }
            }
        }
    }

    /** 有效期为绝对毫秒时间戳，跨进程复用时不续期。 */
    record CachedImage(byte[] body, String contentType, long expires, boolean publicCors) {
    }
}
