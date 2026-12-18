package com.nnm.bot.warframe.runtime.cache;

import com.nnm.bot.warframe.runtime.pojo.dto.vendor.WarframeVendorObservationDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.worldstate.DescendiaRewardSelectionDTO;
import io.github.rdt.support.JsonCodec;
import io.github.rdt.support.KeySpace;
import jakarta.annotation.Resource;
import java.time.Instant;
import com.nnm.bot.warframe.runtime.pojo.dto.vendor.AcrithisSelectionDTO;
import java.util.Map;
import java.util.stream.Collectors;
import org.redisson.api.BatchOptions;
import org.redisson.api.RBatch;
import org.redisson.api.RMapAsync;
import org.redisson.api.RedissonClient;
import org.redisson.client.codec.StringCodec;
import org.springframework.stereotype.Component;

/** 保存不能从游戏快照重建的人工确认，作用域和失效时刻取自对应轮换。 */
@Component
public class WarframeRotationConfirmationCache {
    private static final String ACRITHIS = "warframe-acrithis";
    private static final String SELECTION = "selection";
    private static final String VENDOR_OBSERVATIONS = "warframe-vendor-observations";
    private static final String DESCENDIA_REWARDS = "warframe-descendia-rewards";

    /** 共享 Redis 的键命名空间。 */
    @Resource
    private KeySpace keySpace;

    /** 玄骸确认包含元素与百分比，两者随同一字段原子写入。 */
    @Resource
    private JsonCodec jsonCodec;

    /** 运行期间由所有机器人实例共用的缓存 Redis。 */
    @Resource(name = "rdtCacheRedis")
    private RedissonClient cacheRedisClient;

    /** 读取本周唯一的整组确认。 */
    public AcrithisSelectionDTO acrithis(Instant expiry) {
        String value = read(keySpace.key(ACRITHIS, expiry.toString())).get(SELECTION);
        return value == null ? null : jsonCodec.read(value, AcrithisSelectionDTO.class);
    }

    /** 整组替换或清除，沿用游戏周的绝对截止时间。 */
    public void saveAcrithis(AcrithisSelectionDTO selection) {
        put(keySpace.key(ACRITHIS, selection.expiry().toString()), SELECTION,
            selection.keys().isEmpty() ? null : jsonCodec.write(selection), selection.expiry());
    }

    /** 读取指定商人本轮所有已确认的武器加成。 */
    public Map<String, WarframeVendorObservationDTO> vendorObservations(String vendor, String round) {
        return read(keySpace.key(VENDOR_OBSERVATIONS, vendor + ':' + round)).entrySet().stream().collect(Collectors
            .toMap(Map.Entry::getKey, entry -> jsonCodec.read(entry.getValue(), WarframeVendorObservationDTO.class)));
    }

    /** 保存或清除一件武器的确认，失效时刻是商人的换货时间。 */
    public void saveVendorObservation(WarframeVendorObservationDTO observation, Instant expiry) {
        put(keySpace.key(VENDOR_OBSERVATIONS, observation.vendor() + ':' + observation.round()),
            observation.weaponKey(), observation.element() == null ? null : jsonCodec.write(observation), expiry);
    }

    /** 读取指定周次各楼层和难度的已确认奖励。 */
    public Map<String, String> descendiaSelections(String week) {
        return week == null ? Map.of() : read(keySpace.key(DESCENDIA_REWARDS, week));
    }

    /** 保存或清除一项楼层奖励，失效时刻沿用官方周轮换。 */
    public void saveDescendiaSelection(DescendiaRewardSelectionDTO selection, Instant expiry) {
        put(keySpace.key(DESCENDIA_REWARDS, selection.week()),
            descendiaField(selection.floor(), selection.difficulty()), selection.optionKey(), expiry);
    }

    /** 构造同一周内唯一的楼层与难度字段。 */
    public static String descendiaField(int floor, String difficulty) {
        return difficulty + ':' + floor;
    }

    /** 每个轮换用一次 Redis 调用读取全部确认。 */
    private Map<String, String> read(String key) {
        return cacheRedisClient.<String, String>getMap(key, StringCodec.INSTANCE).readAllMap();
    }

    /** 单字段更新与绝对过期时间原子提交，其他楼层、武器的并发确认不被覆盖。 */
    private void put(String key, String field, String value, Instant expiry) {
        if (value == null) {
            cacheRedisClient.<String, String>getMap(key, StringCodec.INSTANCE).fastRemove(field);
            return;
        }
        RBatch batch = cacheRedisClient.createBatch(BatchOptions.defaults()
            .executionMode(BatchOptions.ExecutionMode.REDIS_WRITE_ATOMIC));
        RMapAsync<String, String> confirmations = batch.getMap(key, StringCodec.INSTANCE);
        confirmations.fastPutAsync(field, value);
        confirmations.expireAsync(expiry);
        batch.execute();
    }
}
