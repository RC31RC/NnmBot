package com.nnm.bot.core.render.engine;

import com.nnm.bot.common.concurrent.SingleFlight;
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
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicLong;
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
    private static final Pattern VERSIONED_IMAGE =
        Pattern.compile("https://[^/?#@]+/[^?#]*[.][0-9a-f]{32,64}[.](?:webp|png|jpg|jpeg)");
    private static final Pattern MAX_AGE = Pattern.compile("(?:^|,)\\s*max-age\\s*=\\s*(\\d{1,10})");
    private static final Pattern LOOPBACK_TEMPLATE_ASSET = Pattern
        .compile("http://(?:localhost|127\\.0\\.0\\.1)(?::[0-9]+)?" + TemplateAssetConstants.PUBLIC_ASSET_URI_PATTERN);
    private static final Set<String> CORS_HEADERS =
        Set.of("origin", "access-control-request-method", "access-control-request-headers");
    static final int MAX_ENTRY_BYTES = 512 * 1024;
    private final LinkedHashMap<String, CachedImage> images = new LinkedHashMap<>(32, .75F, true);
    private final int capacityBytes;
    private final long ttlMillis;
    private final MaterialImageStore store;
    private int sizeBytes;
    /** 单个页面所有路由共用的等待预算。 */
    private final long joinNanos;
    /** 单调页面序号只用于确定等待方向。 */
    private final AtomicLong pageSequence = new AtomicLong();
    /** 只共享已完成校验的字节，Page、Response 和 Route 始终留在各自的 Playwright 线程。 */
    private final Map<String, Download> downloads = new ConcurrentHashMap<>();
    private final SingleFlight<String, CachedImage> resizing = new SingleFlight<>();

    /** 同一引擎的工作实例共享内存和磁盘预算。 */
    MaterialImageCache(RenderProperties.Playwright settings) {
        capacityBytes = settings.getMaxAssetCacheBytes();
        joinNanos = Math.min(settings.getAssetJoinTimeout().toNanos(),
            Math.min(settings.getAssetTimeout().toNanos(), settings.getTemplateArtTimeout().toNanos()));
        ttlMillis = settings.getAssetCacheTtl().toMillis();
        store = new MaterialImageStore(settings.getAssetCacheDirectory(), settings.getMaxDiskAssetCacheBytes(),
            ttlMillis, Clock.systemUTC());
    }

    /** 注册页面独有的路由和计时。页面结束时必须释放未完成的下载占位。 */
    PageAssets attach(Page page, MeterRegistry metrics, String html) {
        PageAssets assets = new PageAssets(metrics, capacityBytes > 0 ? MaterialThumbnail.sources(html) : Set.of());
        if (capacityBytes > 0) {
            page.route("**/*", assets::route);
            page.onResponse(response -> {
                if (response.ok() && assets.started.containsKey(response.request())
                    && (response.url().startsWith("https://")
                        || LOOPBACK_TEMPLATE_ASSET.matcher(response.url()).matches()))
                    assets.received.put(response.url(), response);
            });
            page.onRequestFinished(request -> assets.finishDownload(request, true));
            page.onRequestFailed(request -> assets.finishDownload(request, false));
        }
        return assets;
    }

    /** 在存储层区分命中位置，磁盘回填沿用原过期时间。 */
    private CachedImage lookup(String key, MeterRegistry metrics) {
        CachedImage cached = get(key);
        if (cached != null) {
            BotMetrics.event(metrics, "asset.memory.hit");
            return cached;
        }
        long started = System.nanoTime();
        cached = store.read(key);
        BotMetrics.duration(metrics, "asset.disk.read", System.nanoTime() - started);
        if (cached != null) {
            cacheInMemory(key, cached);
            BotMetrics.event(metrics, "asset.disk.hit");
        }
        return cached;
    }

    /** 原图、缩略图共用内存和磁盘预算，只有已缓存原图的再次访问需要尝试缩放。 */
    private CachedImage thumbnail(String key, CachedImage source, MeterRegistry metrics) {
        return resizing.load(key, () -> {
            CachedImage existing = get(key);
            if (existing != null)
                return existing;
            long started = System.nanoTime();
            CachedImage scaled = MaterialThumbnail.resize(source);
            BotMetrics.duration(metrics, "asset.thumbnail", System.nanoTime() - started);
            if (scaled != source && cacheInMemory(key, scaled)) {
                store.write(key, scaled);
                BotMetrics.event(metrics, "asset.thumbnail.created");
            }
            return scaled;
        }, () -> BotMetrics.event(metrics, "asset.thumbnail.join"));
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

    /** 仅按页面序号从新页等待旧页，避免两页交叉请求不同图标时相互等待。 */
    private record Download(long owner, CompletableFuture<CachedImage> result) {
    }

    /** 页面级下载占位随渲染结束释放，不随浏览器进程常驻。 */
    final class PageAssets implements AutoCloseable {
        private final Map<String, Response> received = new HashMap<>();
        private final Map<Request, Long> started = new HashMap<>();
        private final Map<String, Download> owned = new HashMap<>();
        private final long sequence = pageSequence.incrementAndGet();
        private final MeterRegistry metrics;
        private final Set<String> thumbnails;
        private long remainingNanos = joinNanos;

        /** 仅在当前页面保存资源地址，指标中不写入 URL。 */
        private PageAssets(MeterRegistry metrics, Set<String> thumbnails) {
            this.metrics = metrics;
            this.thumbnails = thumbnails;
        }

        /** 命中时直接交付字节。冷请求仍由 Chromium 下载，沿用浏览器原有的并行加载与协议处理。 */
        private void route(Route route) {
            Request request = route.request();
            if (!"image".equals(request.resourceType())) {
                route.resume();
                return;
            }
            String url = request.url();
            if ((!url.startsWith("https://") && !LOOPBACK_TEMPLATE_ASSET.matcher(url).matches())
                || !"GET".equals(request.method())) {
                route.resume();
                return;
            }
            // 带私有凭据的请求不读写公共缓存，也不进入下载合并。
            Map<String, String> headers = request.allHeaders();
            if (headers.containsKey("authorization") || headers.containsKey("cookie")) {
                route.resume();
                return;
            }
            String key = cacheKey(request);
            String smallKey = thumbnails.contains(url) ? key + "\nthumbnail-" + MaterialThumbnail.EDGE : null;
            CachedImage cached = smallKey == null ? null : lookup(smallKey, metrics);
            if (cached != null) {
                BotMetrics.event(metrics, "asset.thumbnail.hit");
            } else {
                cached = lookup(key, metrics);
                if (cached == null && remainingNanos > 0)
                    cached = shareDownload(key);
                if (cached != null && smallKey != null)
                    cached = thumbnail(smallKey, cached, metrics);
            }
            if (cached == null) {
                BotMetrics.event(metrics, "asset.miss");
                started.put(request, System.nanoTime());
                route.resume();
                return;
            }
            BotMetrics.event(metrics, "asset.hit");
            route.fulfill(new Route.FulfillOptions().setContentType(cached.contentType())
                .setHeaders(cached.publicCors() ? Map.of("Access-Control-Allow-Origin", "*") : Map.of())
                .setBodyBytes(cached.body()));
        }

        /** 仅等待更早页面，超时、响应不可共享或加载失败均回到本页正常请求。 */
        private CachedImage shareDownload(String key) {
            Download candidate = new Download(sequence, new CompletableFuture<>());
            Download running = downloads.putIfAbsent(key, candidate);
            if (running == null) {
                owned.put(key, candidate);
                return get(key);
            }
            if (running.owner() >= sequence)
                return null;
            long begin = System.nanoTime();
            try {
                CachedImage image = running.result().get(remainingNanos, TimeUnit.NANOSECONDS);
                if (image != null && image.expires() > System.currentTimeMillis()) {
                    BotMetrics.event(metrics, "asset.join");
                    return image;
                }
            } catch (TimeoutException timeout) {
                BotMetrics.event(metrics, "asset.join.timeout");
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
            } catch (ExecutionException failure) {
                BotMetrics.event(metrics, "asset.join.failure");
            } finally {
                long elapsed = System.nanoTime() - begin;
                remainingNanos -= elapsed;
                BotMetrics.duration(metrics, "asset.join.wait", elapsed);
            }
            return null;
        }

        /** 只统计回源请求，不把路由直接交付的本机缓存记录成网络耗时。 */
        private void finishDownload(Request request, boolean success) {
            Long begin = started.remove(request);
            if (begin != null) {
                BotMetrics.duration(metrics, "asset.download", System.nanoTime() - begin);
                if (!success)
                    BotMetrics.event(metrics, "asset.download.failure");
            }
        }

        /** 结束时只发布仍在缓存中的合格素材，失败或中断也唤醒等待者。 */
        @Override
        public void close() {
            // 视口重排仍可能触发迟到的图片请求。保留本页路由，但不再认领新的下载。
            remainingNanos = 0;
            received.clear();
            started.clear();
            owned.forEach((key, download) -> {
                downloads.remove(key, download);
                download.result().complete(get(key));
            });
            owned.clear();
        }

        /** 只保存浏览器已解码且响应明确允许共享的公共素材。 */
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
                boolean versioned = explicitAge && VERSIONED_IMAGE.matcher(response.url()).matches();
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
                        if (cacheInMemory(key, image)) {
                            Download download = owned.remove(key);
                            if (download != null) {
                                downloads.remove(key, download);
                                download.result().complete(image);
                            }
                            long writing = System.nanoTime();
                            store.write(key, image);
                            BotMetrics.duration(metrics, "asset.disk.write", System.nanoTime() - writing);
                        }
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
