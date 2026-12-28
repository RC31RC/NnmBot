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
import com.nnm.bot.core.plugin.constant.CommandTemplateScene;
import com.nnm.bot.core.plugin.response.CommandImageCache;
import com.nnm.bot.warframe.constant.SubscriptionTemplateScene;
import com.nnm.bot.warframe.constant.WarframeCacheNames;
import com.nnm.bot.warframe.constant.WarframeCommandCodes;
import com.nnm.bot.warframe.runtime.constant.WarframeWorldStateErrorCode;
import io.micrometer.core.instrument.MeterRegistry;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.Resource;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.Collection;
import java.util.HexFormat;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import org.cache2k.expiry.ExpiryPolicy;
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

    /** 遗物先查询当页报价，再对完整展示快照取摘要，价格变化立即换键。 */
    private static final Set<String> STATIC_COMMANDS =
        Set.of(SystemCommandCodes.HELP, WarframeCommandCodes.TRANSLATION, WarframeCommandCodes.RIVEN_SPLICE,
            WarframeCommandCodes.RELICS);

    /** 个性化结果直接交给原渲染器，避免保留头像、个人订阅和随机插画。 */
    private static final Set<String> PERSONAL_COMMANDS = Set.of(SystemCommandCodes.SIGN_IN, SystemCommandCodes.FENCING,
        WarframeCommandCodes.WATCH_LIST);

    /** 普通成图和跨群通知复用同一有界 cache2k 区域。 */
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

    /** 在请求线程内合并，成功和异常都会移除占位，不保留业务调用结果。 */
    private final SingleFlight<ImageCacheKey, RenderedCommandImage> inFlight = new SingleFlight<>();

    /** 同一缓存区共用权重上限，订阅通知只占用短期窗口，读取不延长有效期。 */
    public static ExpiryPolicy<Object, Object> expiryPolicy(Duration maximum, Duration notificationTtl) {
        long staticMillis = maximum.toMillis();
        long notificationMillis = Math.min(staticMillis, notificationTtl.toMillis());
        return (key, value, started, previous) -> Math.addExact(started,
            key instanceof ImageCacheKey imageKey && imageKey.notification() ? notificationMillis : staticMillis);
    }

    /** {@inheritDoc} 业务和权限检查已经完成，此处只合并同一模板和展示快照对应的截图。 */
    @Override
    public Optional<RenderedCommandImage> renderIfSupported(String commandCode, CommandTemplateScene scene,
        CommandTemplateDTO template, Map<String, Object> data, BotImageRenderer botImageRenderer) {
        String code = CharSequenceUtil.trim(commandCode).toLowerCase(Locale.ROOT);
        boolean usage = CommandTemplateScene.Common.USAGE.code().equals(scene.code());
        if (!usage && PERSONAL_COMMANDS.contains(code))
            return Optional.empty();
        RenderInput input;
        try {
            input = botImageRenderer.snapshot(data);
        } catch (BotImageRenderException failure) {
            throw new SystemException(WarframeWorldStateErrorCode.IMAGE_CACHE_SERIALIZATION_FAILED, failure);
        }
        ImageCacheKey key = cacheKey(code, scene.code(), template.html(), input);
        // 通知行包含本批条件、剩余时间等完整文字，任一变化都会换键。其他动态命令仅共享在途结果。
        boolean retain = key.notification() || ((usage || STATIC_COMMANDS.contains(code)) && !containsTimeField(data));
        Cache cache = retain ? requireCache() : null;
        RenderedCommandImage cached = cache == null ? null : cache.get(key, RenderedCommandImage.class);
        if (cached != null) {
            recordEvent(key, "image.hit");
            return Optional.of(copy(cached));
        }

        RenderedCommandImage image = inFlight.load(key, () -> {
            // 成为加载者之前，前一个请求可能已经完成并退出了合并窗口。
            RenderedCommandImage rechecked = cache == null ? null : cache.get(key, RenderedCommandImage.class);
            if (rechecked != null) {
                recordEvent(key, "image.hit");
                return rechecked;
            }
            recordEvent(key, "image.miss");
            RenderedCommandImage rendered = Objects.requireNonNull(botImageRenderer.renderHtml(template.html(), input),
                "command image renderer returned null");
            // 不完整的图片只共享本次计算，下次请求仍会重新加载缺失素材。
            if (cache != null && rendered.assetsComplete())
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
     * @param scene 场景编码。
     * @param templateHtml 模板页面。
     * @param input 渲染快照。
     * @return 图片缓存键对象。
     */
    private ImageCacheKey cacheKey(String commandCode, String scene, String templateHtml, RenderInput input) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            String templateHash =
                HexFormat.of().formatHex(digest.digest(templateHtml.getBytes(StandardCharsets.UTF_8)));
            return new ImageCacheKey(commandCode, scene, templateHash, input.digest(digest));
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

    /** 静态命令若附带动态展示字段，仅在渲染期间合并。 */
    private static boolean containsTimeField(Object value) {
        if (value instanceof Map<?, ?> fields) {
            for (Map.Entry<?, ?> entry : fields.entrySet()) {
                String key = String.valueOf(entry.getKey()).toLowerCase(Locale.ROOT);
                if (key.contains("remaining") || key.contains("countdown") || key.contains("expiry")
                    || key.contains("activation") || key.endsWith("time") || key.endsWith("timestamp")
                    || key.endsWith("updatedat") || key.endsWith("refreshedat") || containsTimeField(entry.getValue()))
                    return true;
            }
        } else if (value instanceof Collection<?> values) {
            return values.stream().anyMatch(WorldStateCommandImageCache::containsTimeField);
        } else if (value instanceof Object[] values) {
            for (Object field : values)
                if (containsTimeField(field))
                    return true;
        }
        return false;
    }

    /** 缓存独占原始字节；每次交付给发送计划时返回防御性副本。 */
    private static RenderedCommandImage copy(RenderedCommandImage image) {
        return new RenderedCommandImage(image.content().clone(), image.assetsComplete());
    }

    /** 不保留原始模板、事件或收件人，分场景隔离不同有效期。 */
    private record ImageCacheKey(String commandCode, String scene, String templateDigest, String dataDigest) {
        /** 仅订阅通知使用较短有效期。 */
        boolean notification() {
            return WarframeCommandCodes.SUBSCRIBE.equals(commandCode)
                && SubscriptionTemplateScene.NOTIFICATION.code().equals(scene);
        }
    }
}
