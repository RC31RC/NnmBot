package com.nnm.bot.warframe.runtime.cache;

import com.nnm.bot.warframe.runtime.pojo.dto.vendor.AcrithisSelectionDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.vendor.WeeklyShopDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.vendor.WarframeVendorObservationDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.worldstate.DescendiaBatchDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.worldstate.DescendiaRewardSelectionDTO;
import com.nnm.bot.warframe.runtime.rawdata.rotation.WikiSnapshotRawData.Wares;
import io.github.rdt.support.JsonCodec;
import io.github.rdt.support.KeySpace;
import jakarta.annotation.Resource;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.redisson.api.BatchOptions;
import org.redisson.api.RBatch;
import org.redisson.api.RBucketAsync;
import org.redisson.api.RFuture;
import org.redisson.api.RMapAsync;
import org.redisson.api.RScript;
import org.redisson.api.RedissonClient;
import org.redisson.client.codec.StringCodec;
import org.springframework.stereotype.Component;
import tools.jackson.core.type.TypeReference;

/** 保存不能从游戏快照重建的人工确认，作用域和失效时刻取自对应轮换。 */
@Component
public class WarframeRotationConfirmationCache {
    private static final String NATAHGASA = "warframe-natahgasa";
    /** 同一个周键中先检查所有位置，再整体提交。冲突不改变已有字段和过期时间。 */
    private static final String INSERT_REWARDS = """
        for i = 2, #ARGV, 2 do
            if redis.call('hexists', KEYS[1], ARGV[i]) == 1 then return 0 end
        end
        redis.call('hset', KEYS[1], unpack(ARGV, 2))
        redis.call('pexpireat', KEYS[1], ARGV[1])
        return 1
        """;
    private static final String ACRITHIS = "warframe-acrithis";
    private static final TypeReference<WeeklyShopDTO<Wares>> WARES = new TypeReference<>() {};
    private static final TypeReference<WeeklyShopDTO<AcrithisSelectionDTO>> SELECTION = new TypeReference<>() {};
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

    /** 读取娜塔喀萨本周补录。 */
    public WeeklyShopDTO<Wares> natahgasaShop(Instant expiry) {
        return weeklyShop(NATAHGASA, expiry, WARES);
    }

    /** 读取言录使本周选品和苦栓数量。 */
    public WeeklyShopDTO<AcrithisSelectionDTO> acrithisShop(Instant expiry) {
        return weeklyShop(ACRITHIS, expiry, SELECTION);
    }

    /** 未编辑时不创建缓存。 */
    private <T> WeeklyShopDTO<T> weeklyShop(String vendor, Instant expiry, TypeReference<WeeklyShopDTO<T>> type) {
        String value =
            cacheRedisClient.<String>getBucket(keySpace.key(vendor, expiry.toString()), StringCodec.INSTANCE).get();
        return value == null ? WeeklyShopDTO.empty() : jsonCodec.read(value, type.getType());
    }

    /** 在同一商人锁内保存娜塔喀萨补录与价格。 */
    public void saveNatahgasa(Instant expiry, WeeklyShopDTO<Wares> shop) {
        saveShop(NATAHGASA, expiry, shop);
    }

    /** 在同一商人锁内保存言录使选品与价格。 */
    public void saveAcrithis(Instant expiry, WeeklyShopDTO<AcrithisSelectionDTO> shop) {
        saveShop(ACRITHIS, expiry, shop);
    }

    /** 单份 JSON 与周截止时间原子更新。最后一项被撤销时恢复纯采集状态。 */
    private void saveShop(String vendor, Instant expiry, WeeklyShopDTO<?> shop) {
        String key = keySpace.key(vendor, expiry.toString());
        if (shop.selection() == null && shop.quantities().isEmpty()) {
            cacheRedisClient.getBucket(key, StringCodec.INSTANCE).delete();
            return;
        }
        RBatch batch = cacheRedisClient
            .createBatch(BatchOptions.defaults().executionMode(BatchOptions.ExecutionMode.REDIS_WRITE_ATOMIC));
        RBucketAsync<String> bucket = batch.getBucket(key, StringCodec.INSTANCE);
        bucket.setAsync(jsonCodec.write(shop));
        bucket.expireAsync(expiry);
        batch.execute();
    }

    /** 批量补录沿用管理端的周键与字段，跨实例并发确认只能有一方成功。 */
    public boolean saveMissingRewards(DescendiaBatchDTO batch, Instant expiry) {
        List<String> arguments = new ArrayList<>();
        arguments.add(Long.toString(expiry.toEpochMilli()));
        for (DescendiaRewardSelectionDTO selection : batch.selections()) {
            arguments.add(descendiaField(selection.floor(), selection.difficulty()));
            arguments.add(selection.optionKey());
        }
        return cacheRedisClient.getScript(StringCodec.INSTANCE).<Boolean>eval(RScript.Mode.READ_WRITE, INSERT_REWARDS,
            RScript.ReturnType.BOOLEAN, List.of(keySpace.key(DESCENDIA_REWARDS, batch.week())), arguments.toArray());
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

    /** 与后台共用原字段及截止时间。条件写入防止用户确认期间另一实例已填入新的值。 */
    public boolean saveMissingDescendiaSelection(DescendiaRewardSelectionDTO selection, Instant expiry) {
        return putMissing(keySpace.key(DESCENDIA_REWARDS, selection.week()),
            descendiaField(selection.floor(), selection.difficulty()), selection.optionKey(), expiry);
    }

    /** 同一轮同一把武器最多补录一次。 */
    public boolean saveMissingVendorObservation(WarframeVendorObservationDTO observation, Instant expiry) {
        return putMissing(keySpace.key(VENDOR_OBSERVATIONS, observation.vendor() + ':' + observation.round()),
            observation.weaponKey(), jsonCodec.write(observation), expiry);
    }

    /** 条件插入与绝对过期时间原子提交，多个实例同时确认时只接受第一个。 */
    private boolean putMissing(String key, String field, String value, Instant expiry) {
        RBatch batch = cacheRedisClient
            .createBatch(BatchOptions.defaults().executionMode(BatchOptions.ExecutionMode.REDIS_WRITE_ATOMIC));
        RMapAsync<String, String> confirmations = batch.getMap(key, StringCodec.INSTANCE);
        RFuture<Boolean> inserted = confirmations.fastPutIfAbsentAsync(field, value);
        confirmations.expireAsync(expiry);
        batch.execute();
        return inserted.toCompletableFuture().join();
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
        RBatch batch = cacheRedisClient
            .createBatch(BatchOptions.defaults().executionMode(BatchOptions.ExecutionMode.REDIS_WRITE_ATOMIC));
        RMapAsync<String, String> confirmations = batch.getMap(key, StringCodec.INSTANCE);
        confirmations.fastPutAsync(field, value);
        confirmations.expireAsync(expiry);
        batch.execute();
    }
}
