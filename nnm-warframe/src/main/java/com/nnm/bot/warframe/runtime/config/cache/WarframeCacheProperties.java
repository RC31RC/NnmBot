package com.nnm.bot.warframe.runtime.config.cache;

import com.nnm.bot.common.error.SystemException;
import com.nnm.bot.warframe.constant.WarframeCacheErrorCode;
import com.nnm.bot.warframe.persistent.official.constant.WarframeOfficialDataDomain;
import jakarta.annotation.PostConstruct;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;
import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;

/** 单实例缓存预算。容量按条，TTL 从成功写入起计，读取不续期。 */
@Getter
@ConfigurationProperties(prefix = "warframe.cache")
public class WarframeCacheProperties {

    /** 目录按版本换键，记录按业务键装载。每个领域拥有独立容量。 */
    private final CacheRegion datasetSnapshots = new CacheRegion(4, Duration.ofHours(8));
    private final CacheRegion datasetRecords = new CacheRegion(128, Duration.ofHours(1));
    private final CacheRegion languageRecords = new CacheRegion(10_000, Duration.ofHours(6));
    private final Map<String, CacheRegion> datasets = defaultDatasets();
    /** 仅对数据库确认不存在的记录生效。 */
    @Setter
    private Duration negativeTtl = Duration.ofSeconds(45);

    /** 市场目录、普通挂单、拍卖、统计与官方周成交各自独立过期。 */
    private final CacheRegion metadata = new CacheRegion(64, Duration.ofHours(6));
    private final CacheRegion marketOrders = new CacheRegion(32, Duration.ofSeconds(30));
    private final CacheRegion marketAuctions = new CacheRegion(32, Duration.ofSeconds(60));
    private final CacheRegion marketStatistics = new CacheRegion(64, Duration.ofHours(1));
    private final CacheRegion rivenWeekly = new CacheRegion(4, Duration.ofDays(28));

    /** 同一世界状态快照的业务投影，按轮次和静态资料版本失效。 */
    private final CacheRegion projections = new CacheRegion(16, Duration.ofSeconds(30));
    /** 最终 PNG 共用条数、字节数和写入有效期上限。通知另有更短的窗口。 */
    private final CacheRegion worldStateImages = new CacheRegion(32, Duration.ofHours(1));
    @Setter
    private int imageCacheBytes = 32 * 1024 * 1024;
    @Setter
    private Duration notificationImageTtl = Duration.ofSeconds(30);

    /** @return 大关系表分别使用较小热点容量，不把整棵资料树套用统一大容量。 */
    private static Map<String, CacheRegion> defaultDatasets() {
        Map<String, CacheRegion> result = new LinkedHashMap<>();
        result.put(WarframeOfficialDataDomain.DROP_TABLE.domainCode(), new CacheRegion(16, Duration.ofHours(1)));
        result.put(WarframeOfficialDataDomain.REWARD_POOL.domainCode(), new CacheRegion(32, Duration.ofHours(1)));
        result.put(WarframeOfficialDataDomain.BOUNTY.domainCode(), new CacheRegion(64, Duration.ofHours(1)));
        result.put(WarframeOfficialDataDomain.RELIC.domainCode(), new CacheRegion(64, Duration.ofHours(1)));
        return result;
    }

    /** 配置覆盖优先，未单独配置的语言键和普通记录分别使用所属默认预算。 */
    public CacheRegion recordsFor(WarframeOfficialDataDomain domain) {
        return datasets.getOrDefault(domain.domainCode(),
            domain == WarframeOfficialDataDomain.LANGUAGE_STRING ? languageRecords : datasetRecords);
    }

    /** 启动时验证所有区域，禁止缺失 TTL 或使用精度不足一毫秒的期限。 */
    @PostConstruct
    public void validate() {
        validateRegion(datasetSnapshots, "dataset-snapshots");
        validateRegion(datasetRecords, "dataset-records");
        validateRegion(languageRecords, "language-records");
        datasets.forEach((name, region) -> validateRegion(region, "datasets." + name));
        validateTtl(negativeTtl, "negative-ttl");

        validateRegion(metadata, "metadata");
        validateRegion(marketOrders, "market-orders");
        validateRegion(marketAuctions, "market-auctions");
        validateRegion(marketStatistics, "market-statistics");
        validateRegion(rivenWeekly, "riven-weekly");
        if (rivenWeekly.capacity < 4)
            throw new SystemException(WarframeCacheErrorCode.CONFIGURATION_INVALID,
                "warframe.cache.riven-weekly.capacity must be at least 4");

        validateRegion(projections, "projections");
        validateRegion(worldStateImages, "world-state-images");
        validateTtl(notificationImageTtl, "notification-image-ttl");
        if (imageCacheBytes < 1)
            throw new SystemException(WarframeCacheErrorCode.CONFIGURATION_INVALID,
                "warframe.cache.image-cache-bytes must be positive");
    }

    /** 用实际配置路径定位容量或期限错误。 */
    private static void validateRegion(CacheRegion region, String name) {
        if (region == null || region.capacity < 1)
            throw new SystemException(WarframeCacheErrorCode.CONFIGURATION_INVALID,
                "warframe.cache." + name + ".capacity must be positive");
        validateTtl(region.expireAfterWrite, name + ".expire-after-write");
    }

    /** 与底层按毫秒计算的缓存期限一致。 */
    private static void validateTtl(Duration duration, String name) {
        if (duration == null || duration.compareTo(Duration.ofMillis(1)) < 0)
            throw new SystemException(WarframeCacheErrorCode.CONFIGURATION_INVALID,
                "warframe.cache." + name + " must be at least 1ms");
    }

    /** 可绑定的单区配置，未覆盖部分使用该区域的初始化值。 */
    @Getter
    @Setter
    public static class CacheRegion {
        private int capacity;
        private Duration expireAfterWrite;

        /** Spring 绑定新的单数据集覆盖项时采用普通记录的预算。 */
        public CacheRegion() {
            this(128, Duration.ofHours(1));
        }

        /** 指定默认条数和写入后有效期。 */
        CacheRegion(int capacity, Duration expireAfterWrite) {
            this.capacity = capacity;
            this.expireAfterWrite = expireAfterWrite;
        }
    }
}
