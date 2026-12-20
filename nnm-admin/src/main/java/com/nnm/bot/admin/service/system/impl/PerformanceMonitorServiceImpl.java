package com.nnm.bot.admin.service.system.impl;

import com.nnm.bot.admin.config.PerformanceProperties;
import com.nnm.bot.admin.pojo.vo.system.PerformanceClusterVO;
import com.nnm.bot.admin.pojo.vo.system.PerformanceVO.HostVO;
import com.nnm.bot.admin.pojo.vo.system.PerformanceVO.PoolVO;
import com.nnm.bot.admin.pojo.vo.system.PerformanceVO.StageVO;
import com.nnm.bot.admin.pojo.vo.system.PerformanceVO;
import com.nnm.bot.admin.service.system.PerformanceMonitorService;
import com.nnm.bot.core.config.ExecutorProperties;
import com.nnm.bot.core.metrics.BotMetrics;
import io.github.rdt.runtime.PressureSnapshot;
import io.github.rdt.runtime.RuntimeIdentity;
import io.github.rdt.spring.config.RdtClientRouter;
import io.github.rdt.spring.runtime.CpuSource;
import io.github.rdt.spring.runtime.RdtAdmissionProperties;
import io.github.rdt.support.JsonCodec;
import io.github.rdt.support.KeySpace;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import io.micrometer.core.instrument.distribution.ValueAtPercentile;
import jakarta.annotation.Resource;
import java.lang.management.ManagementFactory;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.stream.Collectors;
import lombok.extern.slf4j.Slf4j;
import org.redisson.api.RFuture;
import org.redisson.api.RMapCache;
import org.redisson.client.codec.StringCodec;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.stereotype.Service;

/** 仅按固定清单读取节点仪表，避免收集消息、身份、令牌或不受控的标签。 */
@Service
@Slf4j
public class PerformanceMonitorServiceImpl implements PerformanceMonitorService {
    private static final String DB_MAX = "hikaricp.connections.max";
    /** 按超限状态切换告警，避免管理页面刷新重复刷日志。 */
    private final AtomicBoolean budgetExceeded = new AtomicBoolean();
    private static final String PROCESS_CPU = "process.cpu.usage";
    private static final String FEATURE = "performance";
    private static final String INSTANCES = "instances";
    /** 由 RDT 隔离环境，监控只使用缓存连接。 */
    @Autowired
    private ObjectProvider<RdtClientRouter> rdtClientRouterProvider;
    /** 当前 RDT 采样口径，默认直接使用已经完成的进程采样。 */
    @Autowired(required = false)
    private RdtAdmissionProperties rdtAdmissionProperties;
    @Resource
    private KeySpace keySpace;
    @Resource
    private JsonCodec jsonCodec;
    @Resource
    private PerformanceProperties performanceProperties;
    /** 当前进程共享一次异步读取，等待和解码不占用同步锁。 */
    private RFuture<Map<String, String>> reading;
    private long requestedAt;
    private volatile boolean writeFailed;

    private static final List<String> GAUGES = List.of("nnm.command.ingress.queued", "nnm.command.ingress.running",
        "nnm.command.ingress.dispatching", "nnm.command.ingress.pending.bytes", "nnm.render.active",
        "nnm.render.workers", "nnm.image.weight", "nnm.image.budget", PROCESS_CPU, "hikaricp.connections.active",
        "hikaricp.connections.idle", "hikaricp.connections.pending", DB_MAX, "rdt.queue.handlers.active",
        "rdt.queue.read.waiting", "rdt.queue.read.available", "rdt.queue.handler.available", "rdt.queue.buffer.size",
        "rdt.schedule.reservation", "rdt.schedule.lease.remaining.ms");
    /** 本机 Actuator 仪表。 */
    @Resource
    private MeterRegistry meterRegistry;
    /** 未启用 RDT 时保留空值。 */
    @Autowired
    private ObjectProvider<RuntimeIdentity> runtimeIdentityProvider;
    /** 展示实际生效的队列和虚拟线程预算。 */
    @Resource
    private ExecutorProperties executorProperties;
    /** 读取已初始化的执行器，不触发后台任务。 */
    @Autowired
    private Map<String, ThreadPoolTaskExecutor> taskExecutorsByName;

    /** 仅在独立调度器上写入。字段按稳定实例 ID 覆盖，重启不重复计数。 */
    @Override
    public void publish() {
        try {
            RdtClientRouter router = rdtClientRouterProvider.getIfAvailable();
            if (router == null)
                return;
            PerformanceVO local = snapshot();
            snapshots(router).fastPut(local.instance(), jsonCodec.write(local),
                performanceProperties.getTtl().toMillis(), TimeUnit.MILLISECONDS);
            writeFailed = false;
        } catch (RuntimeException failure) {
            if (!writeFailed)
                log.warn("监控快照上报失败，将在下一轮重试", failure);
            writeFailed = true;
        }
    }

    /** 管理查询只批量读取一次，不逐个探测节点。本机最新采样覆盖 Redis 中的上轮数据。 */
    @Override
    public PerformanceClusterVO cluster() {
        PerformanceVO local = snapshot();
        Map<String, PerformanceVO> nodes = new TreeMap<>();
        nodes.put(local.instance(), local);
        boolean shared = false;
        try {
            RdtClientRouter router = rdtClientRouterProvider.getIfAvailable();
            if (router != null) {
                Map<String, String> encoded =
                    read(router).get(performanceProperties.getReadTimeout().toMillis(), TimeUnit.MILLISECONDS);
                Instant cutoff = Instant.now().minus(performanceProperties.getTtl());
                shared = !writeFailed;
                for (Map.Entry<String, String> entry : encoded.entrySet()) {
                    if (local.instance().equals(entry.getKey()))
                        continue;
                    try {
                        PerformanceVO remote = jsonCodec.read(entry.getValue(), PerformanceVO.class);
                        if (entry.getKey().equals(remote.instance()) && remote.sampledAt().isAfter(cutoff))
                            nodes.put(remote.instance(), remote);
                    } catch (RuntimeException invalid) {
                        shared = false;
                        log.debug("跳过不可解析的监控快照", invalid);
                    }
                }
            }
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
        } catch (ExecutionException | TimeoutException | RuntimeException unavailable) {
            log.debug("共享监控快照不可用，仅返回本机", unavailable);
        }
        checkConnectionBudget(nodes, shared);
        return new PerformanceClusterVO(Instant.now(), local.instance(), shared, List.copyOf(nodes.values()));
    }

    /** 仅使用管理查询已经取得的有效节点快照。采样不完整时不宣告恢复，不触发额外探测。 */
    private void checkConnectionBudget(Map<String, PerformanceVO> nodes, boolean shared) {
        int budget = performanceProperties.getDatabaseConnectionBudget();
        if (budget == 0)
            return;
        long planned = 0;
        boolean complete = shared;
        for (PerformanceVO node : nodes.values()) {
            Double maximum = node.resources().get(DB_MAX);
            if (maximum == null) {
                complete = false;
                continue;
            }
            planned += maximum.longValue();
        }
        if (planned > budget) {
            if (budgetExceeded.compareAndSet(false, true))
                log.warn("已观测节点的数据库连接池上限合计超过集群预算 nodes={} maximum={} budget={}", nodes.size(), planned, budget);
        } else if (complete) {
            budgetExceeded.set(false);
        }
    }

    /** 读超时不取消其他页面的请求，Redis 操作尚未结束时也不重复提交。 */
    private synchronized RFuture<Map<String, String>> read(RdtClientRouter router) {
        long now = System.nanoTime();
        if (reading == null
            || (reading.isDone() && now - requestedAt >= performanceProperties.getReadInterval().toNanos())) {
            reading = snapshots(router).readAllMapAsync();
            requestedAt = now;
        }
        return reading;
    }

    /** 各节点使用同一个环境内的监控专用映射，独立于命令缓存和运行租约。 */
    private RMapCache<String, String> snapshots(RdtClientRouter router) {
        return router.cache().getMapCache(keySpace.key(FEATURE, INSTANCES), StringCodec.INSTANCE);
    }

    /** 按实例汇总累计计数与当前资源水位，不采样请求正文。 */
    private PerformanceVO snapshot() {
        Map<String, Double> resources = new TreeMap<>();
        Runtime runtime = Runtime.getRuntime();
        resources.put("heap.used", (double)(runtime.totalMemory() - runtime.freeMemory()));
        resources.put("heap.max", (double)runtime.maxMemory());
        resources.put("cpu.cores", (double)runtime.availableProcessors());
        resources.put("platform.threads", (double)ManagementFactory.getThreadMXBean().getThreadCount());
        resources.put("ingress.capacity", (double)executorProperties.getCommandIngress().getQueueCapacity());
        resources.put("ingress.bytes", (double)executorProperties.getCommandIngress().getMaxPendingBytes());
        resources.put("application.capacity", (double)executorProperties.getVirtual().getApplicationConcurrency());
        RuntimeIdentity identity = runtimeIdentityProvider.getIfAvailable();
        PressureSnapshot pressure = identity == null ? null : identity.pressure();
        for (String name : GAUGES) {
            // 避免监控刷新改变 RDT 进程 CPU 采样间隔。系统或混合负载不能冒充进程占用。
            if (PROCESS_CPU.equals(name) && pressure != null && rdtAdmissionProperties != null
                && rdtAdmissionProperties.enabled() && rdtAdmissionProperties.cpuSource() == CpuSource.PROCESS) {
                if (pressure.cpuLoad() >= 0 && Double.isFinite(pressure.cpuLoad()))
                    resources.put(name, pressure.cpuLoad());
                continue;
            }
            Gauge gauge = meterRegistry.find(name).gauge();
            double value = gauge == null ? Double.NaN : gauge.value();
            if (Double.isFinite(value) && value >= 0)
                resources.put(name, value);
        }
        Timer acquire = meterRegistry.find("hikaricp.connections.acquire").timer();
        if (acquire != null && acquire.count() > 0)
            resources.put("db.acquire", acquire.mean(TimeUnit.MILLISECONDS));
        Map<String, Long> events = new TreeMap<>();
        meterRegistry.find(BotMetrics.EVENT).counters()
            .forEach(counter -> events.merge(counter.getId().getTag("event"), (long)counter.count(), Long::sum));
        meterRegistry.find("nnm.command.ingress.events").counters().forEach(
            counter -> events.merge("ingress." + counter.getId().getTag("outcome"), (long)counter.count(), Long::sum));
        List<StageVO> stages = meterRegistry.find(BotMetrics.STAGE).timers().stream().map(this::stage)
            .sorted(Comparator.comparingDouble(StageVO::mean).reversed()).toList();
        List<PoolVO> pools = taskExecutorsByName.entrySet().stream().sorted(Map.Entry.comparingByKey())
            .map(entry -> pool(entry.getKey(), entry.getValue())).toList();
        return new PerformanceVO(Instant.now(), ManagementFactory.getRuntimeMXBean().getUptime(),
            identity == null ? "local" : identity.instanceId(), pressure == null ? null : pressure.paused(),
            pressure == null ? List.of() : pressure.reasons(), resources, events, stages, pools, hosts());
    }

    /** 读取线程池已有计数器。 */
    private PoolVO pool(String name, ThreadPoolTaskExecutor executor) {
        return new PoolVO(name, executor.getActiveCount(), executor.getMaxPoolSize(), executor.getQueueSize(),
            executor.getQueueCapacity());
    }

    /** 分位值统一从同一时间窗口读取。 */
    private StageVO stage(Timer timer) {
        ValueAtPercentile[] values = timer.takeSnapshot().percentileValues();
        return new StageVO(timer.getId().getTag("stage"), timer.count(), timer.mean(TimeUnit.MILLISECONDS),
            percentile(values, 0.5), percentile(values, 0.95), percentile(values, 0.99));
    }

    /** 过期的空窗口不显示为零延迟。 */
    private Double percentile(ValueAtPercentile[] values, double target) {
        for (ValueAtPercentile percentile : values) {
            double ms = percentile.value(TimeUnit.MILLISECONDS);
            if (percentile.percentile() == target && ms > 0 && Double.isFinite(ms))
                return ms;
        }
        return null;
    }

    /** 同主机不同状态码合并后按请求次数加权。 */
    private List<HostVO> hosts() {
        return meterRegistry.find("nnm.http.client.requests").timers().stream()
            .collect(Collectors.groupingBy(timer -> timer.getId().getTag("host"))).entrySet().stream()
            .map(entry -> host(entry.getKey(), entry.getValue()))
            .sorted(Comparator.comparingLong(HostVO::count).reversed()).toList();
    }

    /** HTTP 429 同时计入失败总数和限流次数。 */
    private HostVO host(String host, List<Timer> timers) {
        long count = 0, failed = 0, throttled = 0;
        double total = 0;
        for (Timer timer : timers) {
            long samples = timer.count();
            count += samples;
            total += timer.totalTime(TimeUnit.MILLISECONDS);
            if (!"success".equals(timer.getId().getTag("outcome")))
                failed += samples;
            if ("429".equals(timer.getId().getTag("status")))
                throttled += samples;
        }
        return new HostVO(host, count, failed, throttled, count == 0 ? 0 : total / count);
    }
}
