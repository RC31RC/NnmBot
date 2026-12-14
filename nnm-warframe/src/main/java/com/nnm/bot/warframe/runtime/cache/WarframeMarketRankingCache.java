package com.nnm.bot.warframe.runtime.cache;

import com.nnm.bot.warframe.runtime.pojo.dto.market.WarframeMarketPriceSampleDTO;
import io.github.rdt.support.JsonCodec;
import io.github.rdt.support.KeySpace;
import jakarta.annotation.Resource;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import org.redisson.api.RLock;
import org.redisson.api.RMap;
import org.redisson.api.RedissonClient;
import org.redisson.client.codec.StringCodec;
import org.springframework.stereotype.Component;

/** 采样任务和命令通过同一 RDT 缓存库交换市场价格摘要。 */
@Component
public class WarframeMarketRankingCache {
    private static final String MARKET_RANKING_PRICES = "warframe-market-ranking-prices-by-rank";
    private static final String MARKET_RANKING_REFRESH_LOCK = "warframe-market-ranking-refresh-lock";

    /** 按平台隔离行情，避免不同平台的价格混排。 */
    @Resource
    private KeySpace keySpace;
    /** 与其他 RDT 业务缓存使用相同的 JSON 日期格式。 */
    @Resource
    private JsonCodec jsonCodec;
    /** 使用应用配置的共享缓存库。 */
    @Resource(name = "rdtCacheRedis")
    private RedissonClient cacheRedisClient;

    /** 只读取当前分类或采样批次所需的商品摘要。 */
    public Map<String, WarframeMarketPriceSampleDTO> prices(String platform, Set<String> slugs) {
        Map<String, WarframeMarketPriceSampleDTO> prices = new LinkedHashMap<>();
        if (!slugs.isEmpty())
            map(platform).getAll(slugs).forEach((slug, data) ->
                prices.put(slug, jsonCodec.read(data, WarframeMarketPriceSampleDTO.class)));
        return prices;
    }

    /** 返回同一平台的启动补齐与定时采样共用的分布式锁。 */
    public RLock refreshLock(String platform) {
        return cacheRedisClient.getLock(keySpace.key(MARKET_RANKING_REFRESH_LOCK, platform));
    }

    /** 使用原子条件替换。采样失败只更新尝试时间，较早的响应不能覆盖更新的样本。 */
    public void publish(String platform, String slug, WarframeMarketPriceSampleDTO sample) {
        RMap<String, String> prices = map(platform);
        String encoded = jsonCodec.write(sample);
        String previous = prices.putIfAbsent(slug, encoded);
        WarframeMarketPriceSampleDTO previousSample = previous == null ? null
            : jsonCodec.read(previous, WarframeMarketPriceSampleDTO.class);
        if (previousSample != null && previousSample.windowEnd() != null && sample.windowEnd() != null
            && sample.windowEnd().isBefore(previousSample.windowEnd()))
            return;
        if (previousSample != null && previousSample.attemptedAt().isBefore(sample.attemptedAt())) {
            WarframeMarketPriceSampleDTO next = sample.windowEnd() == null
                ? new WarframeMarketPriceSampleDTO(sample.attemptedAt(), previousSample.sampledAt(), previousSample.windowEnd(),
                    previousSample.base(), previousSample.max(), previousSample.tradeDate(),
                    previousSample.todayBase(), previousSample.todayMax())
                : sample;
            prices.replace(slug, previous, next == sample ? encoded : jsonCodec.write(next));
        }
    }

    /** 返回当前平台和环境专用的数据键。 */
    private RMap<String, String> map(String platform) {
        return cacheRedisClient.getMap(keySpace.key(MARKET_RANKING_PRICES, platform), StringCodec.INSTANCE);
    }
}
