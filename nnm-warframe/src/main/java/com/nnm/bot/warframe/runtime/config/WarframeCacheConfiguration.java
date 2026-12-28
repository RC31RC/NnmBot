package com.nnm.bot.warframe.runtime.config;

import com.nnm.bot.core.messaging.render.RenderedCommandImage;
import com.nnm.bot.warframe.runtime.cache.worldstate.WorldStateCommandImageCache;
import com.nnm.bot.warframe.runtime.config.cache.WarframeCacheProperties;
import com.nnm.bot.warframe.runtime.config.cache.WarframeCacheProperties.CacheRegion;
import com.nnm.bot.warframe.constant.WarframeCacheNames;
import com.nnm.bot.warframe.constant.WarframeDatasetCacheNames;
import com.nnm.bot.warframe.persistent.curated.constant.WarframeCommunityDataset;
import com.nnm.bot.warframe.persistent.official.constant.WarframeOfficialDataDomain;
import java.util.concurrent.atomic.AtomicLong;
import org.cache2k.Cache2kBuilder;
import org.cache2k.extra.spring.SpringCache2kCacheManager;
import org.springframework.cache.CacheManager;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
public class WarframeCacheConfiguration {

    private static final AtomicLong CACHE_MANAGER_SEQUENCE = new AtomicLong();

    /**
     * 根据各业务缓存的容量与过期配置注册 cache2k 缓存管理器。
     *
     * @param warframeCacheProperties 当前业务配置。
     * @return 缓存管理器对象。
     */
    @Bean
    public CacheManager cacheManager(WarframeCacheProperties warframeCacheProperties) {
        warframeCacheProperties.validate();
        String managerName = "nnmBotSpringCache-" + CACHE_MANAGER_SEQUENCE.incrementAndGet();
        SpringCache2kCacheManager cacheManager = new SpringCache2kCacheManager(managerName)
            .defaultSetup(builder -> builder.permitNullValues(false).disableStatistics(false))
            .addCaches(builder -> region(builder, WarframeCacheNames.METADATA, warframeCacheProperties.getMetadata()),
                builder -> region(builder, WarframeCacheNames.MARKET_ORDERS, warframeCacheProperties.getMarketOrders()),
                builder -> region(builder, WarframeCacheNames.MARKET_AUCTIONS,
                    warframeCacheProperties.getMarketAuctions()),
                builder -> region(builder, WarframeCacheNames.MARKET_STATISTICS,
                    warframeCacheProperties.getMarketStatistics()),
                builder -> region(builder, WarframeCacheNames.RIVEN_WEEKLY, warframeCacheProperties.getRivenWeekly()),
                builder -> imageRegion(builder, warframeCacheProperties));
        for (WarframeOfficialDataDomain domain : WarframeOfficialDataDomain.values()) {
            if (domain == WarframeOfficialDataDomain.OTHER)
                continue;
            String dataset = WarframeDatasetCacheNames.official(domain);
            CacheRegion records = warframeCacheProperties.getDatasets().getOrDefault(domain.domainCode(),
                domain == WarframeOfficialDataDomain.LANGUAGE_STRING ? warframeCacheProperties.getLanguageRecords()
                    : warframeCacheProperties.getDatasetRecords());
            cacheManager.addCaches(
                builder -> region(builder,
                    WarframeDatasetCacheNames.region(dataset, WarframeDatasetCacheNames.SNAPSHOTS),
                    warframeCacheProperties.getDatasetSnapshots()),
                builder -> region(builder, WarframeDatasetCacheNames.region(dataset, WarframeDatasetCacheNames.RECORDS),
                    records));
        }
        for (WarframeCommunityDataset dataset : WarframeCommunityDataset.values()) {
            cacheManager.addCaches(builder -> region(builder, WarframeDatasetCacheNames
                .region(WarframeDatasetCacheNames.community(dataset), WarframeDatasetCacheNames.SNAPSHOTS),
                warframeCacheProperties.getDatasetSnapshots()));
        }
        cacheManager.setAllowUnknownCache(false);
        return cacheManager;
    }

    /** 小图按最小权重计费以限制条数，大图按实际编码字节计费。 */
    private Cache2kBuilder<?, ?> imageRegion(Cache2kBuilder<?, ?> builder,
        WarframeCacheProperties warframeCacheProperties) {
        CacheRegion images = warframeCacheProperties.getWorldStateImages();
        int budget = warframeCacheProperties.getImageCacheBytes();
        int minimumWeight = Math.ceilDiv(budget, images.getCapacity());
        return builder.name(WarframeCacheNames.WORLD_STATE_IMAGES).expireAfterWrite(images.getExpireAfterWrite())
            // 同一预算内按用途缩短通知有效期，过期读取不能复用旧图。
            .expiryPolicy(WorldStateCommandImageCache.expiryPolicy(images.getExpireAfterWrite(),
                warframeCacheProperties.getNotificationImageTtl()))
            .sharpExpiry(true)
            // 小容量成图集中计算权重，避免按 CPU 划分多个小分区后提前驱逐大图。
            .strictEviction(true).maximumWeight(budget)
            .weigher((key, value) -> Math.max(minimumWeight, ((RenderedCommandImage)value).content().length));
    }

    /**
     * 将单个业务缓存区的容量和生命周期应用到缓存构建器。
     *
     * @param builder 构建器。
     * @param name 当前业务对象的名称。
     * @param cacheRegion 当前业务配置。
     * @return 缓存键构建器对象。
     */
    private Cache2kBuilder<?, ?> region(Cache2kBuilder<?, ?> builder, String name, CacheRegion cacheRegion) {
        Cache2kBuilder<?, ?> configured = builder.name(name).entryCapacity(cacheRegion.getCapacity());
        return cacheRegion.getExpireAfterWrite() == null ? configured.eternal(true)
            : configured.expireAfterWrite(cacheRegion.getExpireAfterWrite());
    }
}
