package com.nnm.bot.warframe.runtime.config.cache;

import cn.hutool.core.util.ObjUtil;
import com.nnm.bot.common.error.SystemException;
import com.nnm.bot.warframe.constant.WarframeCacheErrorCode;
import com.nnm.bot.warframe.persistent.official.constant.WarframeOfficialDataDomain;
import jakarta.annotation.PostConstruct;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.boot.context.properties.ConfigurationProperties;

/** 各 JVM 本地 cache2k 区域的容量（条）和写入过期时间。 */
@ConfigurationProperties(prefix = "warframe.cache")
public class WarframeCacheProperties {

    private final CacheRegion metadata = new CacheRegion(64, Duration.ofHours(6));
    /** 成图缓存权重预算，按编码后图片字节计量。 */
    private int imageCacheBytes = 32 * 1024 * 1024;
    /** 跨群通知仅在同批推送期间短暂复用，受成图全局有效期约束。 */
    private Duration notificationImageTtl = Duration.ofSeconds(30);
    private final CacheRegion projections = new CacheRegion(16, Duration.ofSeconds(30));

    /** @return 订阅通知从成图写入起的复用时长。 */
    public Duration getNotificationImageTtl() {
        return notificationImageTtl;
    }

    /** 绑定通知图片有效期，最小单位为毫秒。 */
    public void setNotificationImageTtl(Duration notificationImageTtl) {
        this.notificationImageTtl = notificationImageTtl;
    }

    /** 获取同一快照内的引用解析缓存配置。 */
    public CacheRegion getProjections() {
        return projections;
    }

    private final CacheRegion worldStateImages = new CacheRegion(32, Duration.ofHours(1));
    private final CacheRegion marketOrders = new CacheRegion(32, Duration.ofSeconds(30));
    private final CacheRegion marketAuctions = new CacheRegion(32, Duration.ofSeconds(60));
    private final CacheRegion marketStatistics = new CacheRegion(64, Duration.ofHours(1));
    private final CacheRegion datasetSnapshots = new CacheRegion(4, Duration.ofHours(8));
    private final CacheRegion datasetRecords = new CacheRegion(128, Duration.ofHours(1));
    private final CacheRegion languageRecords = new CacheRegion(10_000, Duration.ofHours(6));
    private final Map<String, CacheRegion> datasets = defaultDatasets();

    /** 仅在数据库确认查无记录时保留缺失结果，默认 45 秒。 */
    private Duration negativeTtl = Duration.ofSeconds(45);

    /** 保留最近成功的周成交快照，按上游刷新间隔判断陈旧。 */
    private final CacheRegion rivenWeekly = new CacheRegion(4, null);

    /** @return 大关系表分别使用较小热点容量，不把整棵资料树套用统一大容量。 */
    private static Map<String, CacheRegion> defaultDatasets() {
        Map<String, CacheRegion> result = new LinkedHashMap<>();
        result.put(WarframeOfficialDataDomain.DROP_TABLE.domainCode(), new CacheRegion(16, Duration.ofHours(1)));
        result.put(WarframeOfficialDataDomain.REWARD_POOL.domainCode(), new CacheRegion(32, Duration.ofHours(1)));
        result.put(WarframeOfficialDataDomain.BOUNTY.domainCode(), new CacheRegion(64, Duration.ofHours(1)));
        result.put(WarframeOfficialDataDomain.RELIC.domainCode(), new CacheRegion(64, Duration.ofHours(1)));
        return result;
    }

    /** @return 每个数据集的轻量快照容量；条目内的记录规模单独记录。 */
    public CacheRegion getDatasetSnapshots() {
        return datasetSnapshots;
    }

    /** @return 大表按业务键缓存的默认容量。 */
    public CacheRegion getDatasetRecords() {
        return datasetRecords;
    }

    /** @return 语言键热点缓存容量。 */
    public CacheRegion getLanguageRecords() {
        return languageRecords;
    }

    /** @return 按领域代码覆盖的记录缓存配置。 */
    public Map<String, CacheRegion> getDatasets() {
        return datasets;
    }

    /** @return 已确认查无记录的存活时间。 */
    public Duration getNegativeTtl() {
        return negativeTtl;
    }

    /** @param value 已确认查无记录的存活时间。 */
    public void setNegativeTtl(Duration value) {
        negativeTtl = value;
    }

    /**
     * 读取紫卡每周。
     *
     * @return 缓存星区对象。
     */
    public CacheRegion getRivenWeekly() {
        return rivenWeekly;
    }

    /** 普通订单按商品和平台保留完整快照。 */
    public CacheRegion getMarketOrders() {
        return marketOrders;
    }

    /** 拍卖按武器、平台、类型及词条保留完整快照。 */
    public CacheRegion getMarketAuctions() {
        return marketAuctions;
    }

    /**
     * 读取市场统计。
     *
     * @return 缓存星区对象。
     */
    public CacheRegion getMarketStatistics() {
        return marketStatistics;
    }

    /**
     * 读取元数据。
     *
     * @return 缓存星区对象。
     */
    public CacheRegion getMetadata() {
        return metadata;
    }

    /**
     * 读取世界状态图片。
     *
     * @return 缓存星区对象。
     */
    public CacheRegion getWorldStateImages() {
        return worldStateImages;
    }

    /** 返回成图缓存字节预算。 */
    public int getImageCacheBytes() {
        return imageCacheBytes;
    }

    /** 设置单节点缓存预算。 */
    public void setImageCacheBytes(int imageCacheBytes) {
        this.imageCacheBytes = imageCacheBytes;
    }

    /**
     * 校验当前配置或输入是否满足业务约束。
     */
    @PostConstruct
    public void validate() {
        validate(metadata, "warframe.cache.metadata", true);
        if (imageCacheBytes < 1) {
            throw new IllegalArgumentException("warframe.cache.image-cache-bytes must be positive");
        }
        validate(projections, "warframe.cache.projections", true);
        validate(worldStateImages, "warframe.cache.world-state-images", true);
        if (notificationImageTtl == null || notificationImageTtl.compareTo(Duration.ofMillis(1)) < 0)
            throw new SystemException(WarframeCacheErrorCode.CONFIGURATION_INVALID,
                "warframe.cache.notification-image-ttl must be at least 1ms");
        validate(marketOrders, "warframe.cache.market-orders", true);
        validate(marketAuctions, "warframe.cache.market-auctions", true);
        validate(marketStatistics, "warframe.cache.market-statistics", true);
        validate(datasetSnapshots, "warframe.cache.dataset-snapshots", true);
        validate(datasetRecords, "warframe.cache.dataset-records", true);
        validate(languageRecords, "warframe.cache.language-records", true);
        datasets.forEach((name, region) -> validate(region, "warframe.cache.datasets." + name, true));
        if (negativeTtl == null || negativeTtl.isNegative() || negativeTtl.isZero())
            throw new SystemException(WarframeCacheErrorCode.CONFIGURATION_INVALID,
                "Dataset negative TTL must be positive");
        validate(rivenWeekly, "warframe.cache.riven-weekly", false);
        if (rivenWeekly.capacity < 4) {
            throw new SystemException(WarframeCacheErrorCode.CONFIGURATION_INVALID,
                "warframe.cache.riven-weekly.capacity must be at least 4");
        }
    }

    /**
     * 校验当前配置或输入是否满足业务约束。
     *
     * @param region 星区。
     * @param name 当前业务对象的名称。
     * @param expiryRequired 到期必要。
     */
    private void validate(CacheRegion region, String name, boolean expiryRequired) {
        if (region == null)
            throw new SystemException(WarframeCacheErrorCode.CONFIGURATION_INVALID, name + " must be configured");
        if (region.capacity < 1) {
            throw new SystemException(WarframeCacheErrorCode.CONFIGURATION_INVALID,
                name + ".capacity must be at least 1");
        }
        if (expiryRequired && (ObjUtil.isNull(region.expireAfterWrite) || region.expireAfterWrite.isZero()
            || region.expireAfterWrite.isNegative())) {
            throw new SystemException(WarframeCacheErrorCode.CONFIGURATION_INVALID,
                name + ".expire-after-write must be positive");
        }
    }

    public static class CacheRegion {

        private int capacity;
        private Duration expireAfterWrite;

        /** 创建可由配置绑定的单数据集覆盖项。 */
        public CacheRegion() {
            this(128, Duration.ofHours(1));
        }

        /**
         * 构造有界缓存区域。
         *
         * @param capacity 最大条目数。
         * @param expireAfterWrite 写入过期时间；为空时由版本失效管理。
         */
        CacheRegion(int capacity, Duration expireAfterWrite) {
            this.capacity = capacity;
            this.expireAfterWrite = expireAfterWrite;
        }

        /**
         * 读取容量。
         *
         * @return 当前操作计算或读取的数值。
         */
        public int getCapacity() {
            return capacity;
        }

        /**
         * 设置容量。
         *
         * @param capacity 容量。
         */
        public void setCapacity(int capacity) {
            this.capacity = capacity;
        }

        /**
         * 读取过期后续写入。
         *
         * @return 时长对象。
         */
        public Duration getExpireAfterWrite() {
            return expireAfterWrite;
        }

        /**
         * 设置过期后续写入。
         *
         * @param expireAfterWrite 过期后续写入。
         */
        public void setExpireAfterWrite(Duration expireAfterWrite) {
            this.expireAfterWrite = expireAfterWrite;
        }
    }
}
