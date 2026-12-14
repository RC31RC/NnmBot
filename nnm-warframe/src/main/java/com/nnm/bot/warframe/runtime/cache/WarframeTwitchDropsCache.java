package com.nnm.bot.warframe.runtime.cache;

import com.nnm.bot.warframe.runtime.pojo.dto.twitch.WarframeTwitchDropsSnapshotDTO;
import io.github.rdt.support.JsonCodec;
import io.github.rdt.support.KeySpace;
import jakarta.annotation.Resource;
import java.time.Duration;
import java.util.Optional;
import org.redisson.api.RBucket;
import org.redisson.api.RedissonClient;
import org.redisson.client.codec.StringCodec;
import org.springframework.stereotype.Component;

/** 在各实例间共享已校验的 Twitch 活动和上游请求间隔。 */
@Component
public class WarframeTwitchDropsCache {
    private static final String KEY_GROUP = "warframe-twitch-drops";
    private static final String SNAPSHOT = "snapshot-v2";
    private static final String REQUEST_INTERVAL = "request-interval";

    /** 环境及应用身份隔离。 */
    @Resource
    private KeySpace keySpace;
    /** 使用 RDT 缓存库与其他公开数据共用连接。 */
    @Resource(name = "rdtCacheRedis")
    private RedissonClient cacheRedisClient;
    /** 以标准日期格式储存已确认的目录。 */
    @Resource
    private JsonCodec jsonCodec;

    /** 在同一集群内尝试认领本次查询的上游请求名额。 */
    public boolean reserveRefresh(Duration interval) {
        return bucket(REQUEST_INTERVAL).setIfAbsent("1", interval);
    }

    /** @return 最后一次有效扫描，包括成功但没有活动的结果。 */
    public Optional<WarframeTwitchDropsSnapshotDTO> latest() {
        String encoded = bucket(SNAPSHOT).get();
        return encoded == null ? Optional.empty()
            : Optional.of(jsonCodec.read(encoded, WarframeTwitchDropsSnapshotDTO.class));
    }

    /** 发布已校验的目录，失败路径不会调用此方法。 */
    public void publish(WarframeTwitchDropsSnapshotDTO snapshot, Duration retention) {
        bucket(SNAPSHOT).set(jsonCodec.write(snapshot), retention);
    }

    /** @return 当前应用环境的缓存键。 */
    private RBucket<String> bucket(String key) {
        return cacheRedisClient.getBucket(keySpace.key(KEY_GROUP, key), StringCodec.INSTANCE);
    }
}
