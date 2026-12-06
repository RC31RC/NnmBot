package com.nnm.bot.warframe.runtime.startup;

import com.nnm.bot.warframe.runtime.service.riven.WarframeRivenDailyRefreshService;

import io.github.rdt.schedule.RedisShardFence;
import io.github.rdt.schedule.TaskExecutionContext;
import io.github.rdt.schedule.TaskShard;
import io.github.rdt.support.KeySpace;
import jakarta.annotation.Resource;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.atomic.AtomicBoolean;
import org.redisson.api.RLock;
import org.redisson.api.RScript;
import org.redisson.api.RedissonClient;
import org.redisson.client.codec.StringCodec;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.TaskScheduler;
import org.springframework.stereotype.Component;

import static com.nnm.bot.warframe.runtime.constant.WarframeRivenRefreshConstants.TASK_ID;

/** 由 NnmBot 的启动协调器发起紫卡缺项补齐，使用 Redis 权限保护业务写入。 */
@Component
@ConditionalOnProperty(prefix = "rdt", name = "enabled", havingValue = "true", matchIfMissing = true)
public class WarframeRivenStartupBackfill {
    private static final Duration STARTUP_WRITE_LEASE = Duration.ofSeconds(30);
    private static final Duration STARTUP_WRITE_LEASE_RENEWAL_INTERVAL = STARTUP_WRITE_LEASE.dividedBy(3);
    private static final String STARTUP_ASSIGNMENT_SUFFIX = "startup";
    private static final String STARTUP_LEASE_LOCK_KEYSPACE = "riven-startup-backfill-lock";

    private static final String ACQUIRE_STARTUP_WRITE_LEASE = """
        if not redis.call('SET', KEYS[2], ARGV[1], 'NX', 'PX', ARGV[2]) then
            return math.max(1, redis.call('PTTL', KEYS[2]))
        end
        redis.call('HSET', KEYS[1], 'epoch', ARGV[1])
        redis.call('PEXPIRE', KEYS[1], ARGV[2])
        return 0
        """;
    private static final String RENEW_STARTUP_WRITE_LEASE = RedisShardFence.REQUIRE_CURRENT + """
        redis.call('PEXPIRE', KEYS[1], ARGV[2])
        redis.call('PEXPIRE', KEYS[2], ARGV[2])
        return 1
        """;
    private static final String RELEASE_STARTUP_WRITE_LEASE = RedisShardFence.REQUIRE_CURRENT + """
        return redis.call('DEL', KEYS[1], KEYS[2])
        """;

    /** 补齐校验与紫卡结果写入使用同一个 Redis 库及槽位。 */
    @Resource(name = "rdtCacheRedis")
    private RedissonClient cacheRedisClient;
    /** 与日刷新共用单调递增的认领序号。 */
    @Resource(name = "rdtRuntimeRedis")
    private RedissonClient runtimeRedisClient;
    /** 提供与缓存和 RDT 工作项一致的命名空间。 */
    @Resource
    private KeySpace keySpace;
    /** 启动工作存在时短间隔续租，工作结束后取消。 */
    @Resource(name = "taskScheduler")
    private TaskScheduler taskScheduler;
    /** 共享缺项计划、上游限流和发布逻辑。 */
    @Resource
    private WarframeRivenDailyRefreshService warframeRivenDailyRefreshService;

    /**
     * 等待同集群中的首次补齐结束，然后只处理仍缺少的结果。等锁期间由 Redisson 通知唤醒。 应用退出中断等待时直接结束。
     */
    public void fillMissingResults() {
        RLock startupBackfillLock = cacheRedisClient.getLock(keySpace.key(STARTUP_LEASE_LOCK_KEYSPACE, TASK_ID));
        try {
            startupBackfillLock.lockInterruptibly();
            try {
                fillMissingResultsUnderStartupWriteLease(startupBackfillLock);
            } finally {
                if (startupBackfillLock.isHeldByCurrentThread()) {
                    startupBackfillLock.unlock();
                }
            }
        } catch (InterruptedException interruptedException) {
            Thread.currentThread().interrupt();
        }
    }

    /**
     * 为启动执行建立独立的写入租约，再复用业务的单项认领。Redis 在提交时校验租约， 即使旧进程在本地检查之后阻塞，过期的 HTTP 响应也无法写入结果。
     *
     * @param startupBackfillLock 用于排队等待启动补齐的分布式锁
     * @throws InterruptedException 关闭应用时取消上游限流等待
     */
    private void fillMissingResultsUnderStartupWriteLease(RLock startupBackfillLock) throws InterruptedException {
        String startupAssignmentKey = keySpace.shardAssignmentPrefix(TASK_ID) + STARTUP_ASSIGNMENT_SUFFIX;
        String startupLeaseToken = UUID.randomUUID().toString();
        RedisShardFence startupRedisFence =
            new RedisShardFence(startupAssignmentKey, startupAssignmentKey + ":permit", startupLeaseToken);
        RScript startupLeaseScript = cacheRedisClient.getScript(StringCodec.INSTANCE);
        List<Object> startupLeaseKeys = List.of(startupRedisFence.assignmentKey(), startupRedisFence.permitKey());
        long startupWriteLeaseMillis = STARTUP_WRITE_LEASE.toMillis();
        // 进程异常退出时，两种租约可能相差一个续租周期，等写入租约真正过期再认领。
        while (true) {
            long previousLeaseRemainingMillis =
                startupLeaseScript.eval(RScript.Mode.READ_WRITE, ACQUIRE_STARTUP_WRITE_LEASE, RScript.ReturnType.LONG,
                    startupLeaseKeys, startupLeaseToken, startupWriteLeaseMillis);
            if (previousLeaseRemainingMillis == 0) {
                break;
            }
            Thread.sleep(Duration.ofMillis(previousLeaseRemainingMillis));
        }
        ScheduledFuture<?> startupLeaseRenewal = null;
        try {
            AtomicBoolean startupLeaseHeld = new AtomicBoolean(true);
            long startupWorkerThreadId = Thread.currentThread().threadId();
            startupLeaseRenewal = taskScheduler.scheduleAtFixedRate(() -> {
                if (!startupBackfillLock.isHeldByThread(startupWorkerThreadId)) {
                    startupLeaseHeld.set(false);
                    return;
                }
                long leaseRenewed = startupLeaseScript.eval(RScript.Mode.READ_WRITE, RENEW_STARTUP_WRITE_LEASE,
                    RScript.ReturnType.LONG, startupLeaseKeys, startupLeaseToken, startupWriteLeaseMillis);
                if (leaseRenewed == 0) {
                    startupLeaseHeld.set(false);
                }
            }, taskScheduler.getClock().instant().plus(STARTUP_WRITE_LEASE_RENEWAL_INTERVAL),
                STARTUP_WRITE_LEASE_RENEWAL_INTERVAL);
            long fencingVersion =
                runtimeRedisClient.getAtomicLong(keySpace.taskFencingVersionKey(TASK_ID)).incrementAndGet();
            TaskExecutionContext startupExecutionContext =
                new TaskExecutionContext(TASK_ID, STARTUP_ASSIGNMENT_SUFFIX + "-" + startupLeaseToken,
                    startupLeaseToken, fencingVersion, startupLeaseHeld::get, startupRedisFence);
            warframeRivenDailyRefreshService.fillMissing(new TaskShard(0, 1), startupExecutionContext);
        } finally {
            if (startupLeaseRenewal != null) {
                startupLeaseRenewal.cancel(false);
            }
            startupLeaseScript.eval(RScript.Mode.READ_WRITE, RELEASE_STARTUP_WRITE_LEASE, RScript.ReturnType.LONG,
                startupLeaseKeys, startupLeaseToken);
        }
    }
}
