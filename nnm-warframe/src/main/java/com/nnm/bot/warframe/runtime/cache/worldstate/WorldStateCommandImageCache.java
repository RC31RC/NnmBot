package com.nnm.bot.warframe.runtime.cache.worldstate;

import cn.hutool.core.text.CharSequenceUtil;
import com.nnm.bot.common.concurrent.SingleFlight;
import com.nnm.bot.common.error.SystemException;
import com.nnm.bot.core.messaging.exception.BotImageRenderException;
import com.nnm.bot.core.messaging.render.BotImageRenderer;
import com.nnm.bot.core.messaging.render.RenderInput;
import com.nnm.bot.core.messaging.render.RenderedCommandImage;
import com.nnm.bot.core.metrics.BotMetrics;
import com.nnm.bot.core.plugin.api.CommandTemplateDTO;
import com.nnm.bot.core.plugin.constant.SystemCommandCodes;
import com.nnm.bot.core.plugin.registry.RuntimeCommand;
import com.nnm.bot.core.plugin.response.CommandImageCache;
import com.nnm.bot.warframe.constant.WarframeCacheNames;
import com.nnm.bot.warframe.constant.WarframeCommandCodes;
import com.nnm.bot.warframe.runtime.config.cache.WarframeCacheProperties;
import com.nnm.bot.warframe.runtime.constant.WarframeWorldStateErrorCode;
import io.micrometer.core.instrument.MeterRegistry;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.Resource;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Collection;
import java.util.HexFormat;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import org.cache2k.operation.CacheInfo;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.stereotype.Service;

/**
 * 命令最终成图的本机缓存，以模板和完整展示数据隔离不同结果。
 *
 * <p>
 * 缓存的是渲染后的图片而不是模板中间结果，所有机器人渠道可直接复用。 同一个键的首个请求负责渲染，其余并发请求等待同一结果，避免浏览器渲染被放大。
 * </p>
 */
@Service
public class WorldStateCommandImageCache implements CommandImageCache {
    /** 可选的本机运行指标。 */
    @Autowired(required = false)
    private MeterRegistry meterRegistry;

    private static final ZoneId CHINA_ZONE = ZoneId.of("Asia/Shanghai");
    private static final Set<String> DAILY_COMMANDS =
        Set.of(WarframeCommandCodes.ARBITRATION);

    @Resource
    private CacheManager cacheManager;

    /** 只读取 cache2k 的容量统计，不遍历缓存条目。 */
    @PostConstruct
    void bindMetrics() {
        if (meterRegistry != null && requireCache().getNativeCache() instanceof org.cache2k.Cache<?, ?> images) {
            meterRegistry.gauge("nnm.image.weight", images, cache -> CacheInfo.of(cache).getTotalWeight());
            meterRegistry.gauge("nnm.image.budget", images, cache -> CacheInfo.of(cache).getMaximumWeight());
        }
    }

    private final SingleFlight<ImageCacheKey, RenderedCommandImage> inFlight = new SingleFlight<>();

    /**
     * 按模板和完整展示快照合并同一张图片的并发渲染。
     *
     * @param command 命令。
     * @param template 当前群组和场景选中的模板。
     * @param data 当前操作的数据。
     * @param botImageRenderer 渲染器。
     * @return 匹配的业务结果；没有有效数据时为空。
     */
    @Override
    public Optional<RenderedCommandImage> renderIfSupported(RuntimeCommand command, CommandTemplateDTO template,
        Map<String, Object> data, BotImageRenderer botImageRenderer) {
        RenderInput input;
        try {
            input = botImageRenderer.snapshot(data);
        } catch (BotImageRenderException failure) {
            throw new SystemException(WarframeWorldStateErrorCode.IMAGE_CACHE_SERIALIZATION_FAILED, failure);
        }
        ImageCacheKey key = cacheKey(command.descriptor().code(), template.html(), data, input);
        Cache cache = requireCache();
        RenderedCommandImage cached = cache.get(key, RenderedCommandImage.class);
        if (cached != null) {
            recordEvent(key, "image.hit");
            return Optional.of(copy(cached));
        }

        RenderedCommandImage image = inFlight.load(key, () -> {
            // 成为加载者之前，前一个请求可能已经完成并退出了合并窗口。
            RenderedCommandImage rechecked = cache.get(key, RenderedCommandImage.class);
            if (rechecked != null) {
                recordEvent(key, "image.hit");
                return rechecked;
            }
            recordEvent(key, "image.miss");
            RenderedCommandImage rendered = Objects.requireNonNull(botImageRenderer.renderHtml(template.html(), input),
                "command image renderer returned null");
            // 不完整的图片只共享本次计算，下次请求仍会重新加载缺失素材。
            if (rendered.assetsComplete())
                cache.put(key, rendered);
            return rendered;
        }, () -> recordEvent(key, "image.join"));
        return Optional.of(copy(image));
    }

    /**
     * 取得配置中必须存在的缓存区域。
     *
     * @return 缓存对象。
     */
    private Cache requireCache() {
        Cache cache = cacheManager.getCache(WarframeCacheNames.WORLD_STATE_IMAGES);
        if (cache == null) {
            throw new IllegalStateException("Missing cache region " + WarframeCacheNames.WORLD_STATE_IMAGES);
        }
        return cache;
    }

    /**
     * 构造当前业务请求使用的缓存键。
     *
     * @param commandCode 命令代码。
     * @param templateHtml 模板页面。
     * @param data 当前操作的数据。
     * @return 图片缓存键对象。
     */
    private ImageCacheKey cacheKey(String commandCode, String templateHtml, Map<String, Object> data,
        RenderInput input) {
        String normalizedCode = CharSequenceUtil.trim(commandCode).toLowerCase(Locale.ROOT);
        String dayBucket = DAILY_COMMANDS.contains(normalizedCode) ? LocalDate.now(CHINA_ZONE).toString() : "";
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            String templateHash = HexFormat.of().formatHex(digest.digest(templateHtml.getBytes(StandardCharsets.UTF_8)));
            return new ImageCacheKey(normalizedCode, templateHash, input.digest(digest), dayBucket, precision(data));
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is unavailable", exception);
        }
    }

    /** 保留全局指标，按注册命令统计复用效果，不记录用户输入或商品名。 */
    private void recordEvent(ImageCacheKey key, String event) {
        BotMetrics.event(meterRegistry, event);
        if (meterRegistry != null)
            meterRegistry.counter("nnm.image.requests", "command", key.commandCode(), "event", event).increment();
    }

    /** 数据始终先查，成图只复用完全相同的展示快照。动态卡片默认保留一个世界状态轮询周期。 */
    public static long expiryTime(Object key, long startMillis, WarframeCacheProperties warframeCacheProperties) {
        long ceiling = warframeCacheProperties.getWorldStateImages().getExpireAfterWrite().toMillis();
        if (!(key instanceof ImageCacheKey image))
            return startMillis + ceiling;
        long lifetime = switch (image.commandCode()) {
            case WarframeCommandCodes.MARKET, WarframeCommandCodes.MARKET_BATCH_PRICE ->
                warframeCacheProperties.getMarketOrders().getExpireAfterWrite().toMillis();
            case WarframeCommandCodes.MARKET_RIVEN, WarframeCommandCodes.MARKET_LICH ->
                warframeCacheProperties.getMarketAuctions().getExpireAfterWrite().toMillis();
            case WarframeCommandCodes.ARBITRATION, WarframeCommandCodes.EFFICIENT_ARBITRATION,
                WarframeCommandCodes.WEEKLY_REWARDS, WarframeCommandCodes.CALENDAR_1999,
                WarframeCommandCodes.CIRCUIT, WarframeCommandCodes.CLAN_INITIATIVE,
                WarframeCommandCodes.DESCENTS, WarframeCommandCodes.WEAPON_VENDORS,
                WarframeCommandCodes.RANKING, WarframeCommandCodes.RIVEN_PRICE_TREND,
                WarframeCommandCodes.WIKI, SystemCommandCodes.HELP -> TimeUnit.HOURS.toMillis(1);
            default -> TimeUnit.MINUTES.toMillis(2);
        };
        return startMillis + Math.min(ceiling, Math.min(lifetime, image.tickMillis()));
    }

    /** 倒计时原文始终参与摘要。精度只控制旧图回收，不向下取整任何业务时间。 */
    private static long precision(Object value) {
        long tick = Long.MAX_VALUE;
        if (value instanceof Map<?, ?> map) {
            for (Map.Entry<?, ?> entry : map.entrySet()) {
                Object field = entry.getValue();
                if (("remaining".equals(entry.getKey()) || "countdown".equals(entry.getKey()))
                    && field instanceof String text && !text.isBlank()) {
                    tick = Math.min(tick, text.contains("秒") ? TimeUnit.SECONDS.toMillis(1) : TimeUnit.MINUTES.toMillis(1));
                } else {
                    tick = Math.min(tick, precision(field));
                }
            }
        } else if (value instanceof Collection<?> values) {
            for (Object field : values)
                tick = Math.min(tick, precision(field));
        } else if (value instanceof Object[] values) {
            for (Object field : values)
                tick = Math.min(tick, precision(field));
        }
        return tick;
    }

    /** 缓存独占原始字节；每次交付给发送计划时返回防御性副本。 */
    private static RenderedCommandImage copy(RenderedCommandImage image) {
        return new RenderedCommandImage(image.content().clone(), image.assetsComplete());
    }

    private record ImageCacheKey(String commandCode, String templateDigest, String dataDigest, String dayBucket,
        long tickMillis) {
    }
}
