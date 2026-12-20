package com.nnm.bot.warframe.runtime.service.worldstate.impl;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.ArrayList;
import java.util.List;
import com.nnm.bot.warframe.runtime.pojo.dto.worldstate.WorldStateDTO.SyndicateMissionDTO;
import com.nnm.bot.core.metrics.BotMetrics;
import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.beans.factory.annotation.Autowired;
import cn.hutool.core.util.StrUtil;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.nnm.bot.common.error.SystemException;
import com.nnm.bot.warframe.constant.WarframeManagementErrorCode;
import com.nnm.bot.common.http.HttpClient.HttpResult;
import com.nnm.bot.core.task.service.TaskProgressReporter;
import com.nnm.bot.warframe.runtime.cache.worldstate.WorldStateRuntimeSnapshot;
import com.nnm.bot.warframe.runtime.client.worldstate.WarframeWorldStateApiClient;
import com.nnm.bot.warframe.runtime.event.worldstate.WorldStateUpdatedEvent;
import com.nnm.bot.warframe.runtime.mapper.worldstate.OfficialWorldStateMapper;
import com.nnm.bot.warframe.runtime.pojo.dto.worldstate.WorldStateDTO;
import com.nnm.bot.warframe.runtime.config.worldstate.WarframeBountyCycleProperties;
import com.nnm.bot.warframe.runtime.rawdata.worldstate.OfficialWorldStateRawData;
import com.nnm.bot.warframe.runtime.service.worldstate.WarframeBountyCycleService;
import com.nnm.bot.warframe.runtime.service.worldstate.WarframeInvasionEnrichmentService;
import com.nnm.bot.warframe.runtime.service.worldstate.WarframeCycleService;
import com.nnm.bot.warframe.runtime.service.worldstate.WarframeWorldStateService;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.core.task.AsyncTaskExecutor;
import org.springframework.core.task.TaskRejectedException;
import org.springframework.stereotype.Service;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.CancellationException;
import java.util.function.Supplier;
import java.util.Objects;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicReference;
import java.util.concurrent.locks.ReentrantLock;

/** 编排官方动态数据下载、类型绑定、补全与原子快照发布。 */
@Slf4j
@Service
public class WarframeWorldStateServiceImpl implements WarframeWorldStateService {
    /** 可选的本机运行指标。 */
    @Autowired(required = false)
    private MeterRegistry meterRegistry;

    private final ReentrantLock refreshLock = new ReentrantLock();
    /** 上游若不响应取消，直到实际退出才允许同一来源再次请求，避免占完其他来源的执行槽。 */
    private final Set<String> runningSources = ConcurrentHashMap.newKeySet();

    /** 发布单实例内的世界状态更新事件，不承担 MQ 投递。 */
    @Resource
    private ApplicationEventPublisher applicationEventPublisher;
    /** 绑定官方 JSON 输入的 Jackson 映射器。 */
    @Resource
    private ObjectMapper objectMapper;
    /** 官方世界状态 HTTP 客户端。 */
    @Resource
    private WarframeWorldStateApiClient warframeWorldStateApiClient;
    /** 类型化原始对象到稳定运行时 DTO 的映射器。 */
    @Resource
    private OfficialWorldStateMapper officialWorldStateMapper;
    /** 根据已配置时间锚点补全本地周期。 */
    @Resource
    private WarframeCycleService warframeCycleService;
    /** 编排赏金动态补充信息与官方静态数据解析。 */
    @Resource
    private WarframeBountyCycleService warframeBountyCycleService;
    /** 只补全匹配官方轮次的双方入侵任务；失败仍发布官方结果。 */
    @Resource
    private WarframeInvasionEnrichmentService warframeInvasionEnrichmentService;
    /** 独立运行各路补充读取，避免占用世界状态刷新线程。 */
    @Resource(name = "worldStateSupplementExecutor")
    private AsyncTaskExecutor supplementExecutor;
    /** 可选来源的共同截止时间。 */
    @Resource
    private WarframeBountyCycleProperties warframeBountyCycleProperties;
    /** 最近一次完整的本机快照，所有分区必须一起替换。 */
    private final AtomicReference<WorldStateRuntimeSnapshot> currentSnapshot = new AtomicReference<>();

    /**
     * 一次替换完整快照，避免原始输入与展示结果来自不同响应。
     *
     * @param newSnapshot 新建快照。
     */
    private void applySnapshot(WorldStateRuntimeSnapshot newSnapshot) {
        WorldStateDTO newState = Objects.requireNonNull(newSnapshot.state(), "newSnapshot.state must not be null");
        WorldStateRuntimeSnapshot oldSnapshot = currentSnapshot.getAndSet(newSnapshot);
        if (oldSnapshot == null)
            log.info("Initial world state loaded");
        applicationEventPublisher
            .publishEvent(new WorldStateUpdatedEvent(oldSnapshot == null ? null : oldSnapshot.state(), newState, null));
    }

    /**
     * 读取当前状态并重算由本机时钟驱动的周期。
     *
     * @return 已经解析并校验的世界状态快照。
     */
    @Override
    public WorldStateDTO getCurrentState() {
        WorldStateRuntimeSnapshot worldStateRuntimeSnapshot = getCurrentSnapshot();
        return worldStateRuntimeSnapshot == null ? null
            : warframeCycleService.resolve(worldStateRuntimeSnapshot.state());
    }

    /**
     * 读取最近一次成功的原始数据和解析结果。
     *
     * @return 最近一次完整的本机快照，所有分区必须一起替换。
     */
    @Override
    public WorldStateRuntimeSnapshot getCurrentSnapshot() {
        return currentSnapshot.get();
    }

    /**
     * 供定时任务和管理端共用的刷新入口；失败时不替换已有成功快照。
     *
     * @param reporter 向管理端任务提交进度的回调。
     * @return 已经解析并校验的世界状态快照。
     */
    @Override
    public WorldStateDTO refresh(TaskProgressReporter reporter) {
        refreshLock.lock();
        try {
            TaskProgressReporter progress = reporter == null ? TaskProgressReporter.noop() : reporter;
            progress.report("DOWNLOADING_WORLD_STATE", "正在拉取 Warframe 世界数据");
            HttpResult httpResult = warframeWorldStateApiClient.fetchWorldStateResult();
            if (httpResult == null || !httpResult.isSuccess() || StrUtil.isBlank(httpResult.body())) {
                // 保留最近一次成功的 JVM 内存快照，由本机下一个轮询周期重试。
                throw new SystemException(WarframeManagementErrorCode.WORLD_STATE_REFRESH_FAILED, "世界状态上游响应失败或为空");
            }
            progress.report("PARSING_WORLD_STATE", "正在解析 Warframe 世界数据");
            String source = "warframe-official";
            OfficialWorldStateRawData rawData;
            try {
                rawData = objectMapper.readValue(httpResult.body(), OfficialWorldStateRawData.class);
            } catch (JsonProcessingException exception) {
                throw new SystemException(WarframeManagementErrorCode.WORLD_STATE_REFRESH_FAILED, "官方世界状态字段绑定失败",
                    exception);
            }
            WorldStateDTO official = officialWorldStateMapper.map(rawData, source, httpResult.body());
            WorldStateDTO state = warframeCycleService.resolve(enrich(official));
            applySnapshot(new WorldStateRuntimeSnapshot(rawData, state, source, state.metadata().contentDigest(),
                state.metadata().fetchedAt()));
            progress.complete("Warframe 世界数据已更新");
            return state;
        } finally {
            refreshLock.unlock();
        }
    }

    /** 各来源只替换自己负责的集团，保留官方顺序。即使首个任务超时也接收其余已经完成的结果。 */
    private WorldStateDTO enrich(WorldStateDTO official) {
        long deadline = System.nanoTime() + warframeBountyCycleProperties.getSupplementTimeout().toNanos();
        List<Future<WorldStateDTO>> tasks = new ArrayList<>();
        try {
            Future<WorldStateDTO> bounty =
                submit("bounty", () -> warframeBountyCycleService.enrichOracleSyndicates(official));
            tasks.add(bounty);
            Future<WorldStateDTO> camps = submit("camps", () -> warframeBountyCycleService.enrichCetusCamps(official));
            tasks.add(camps);
            Future<WorldStateDTO> fornax = submit("fornax", () -> warframeBountyCycleService.enrichFornax(official));
            tasks.add(fornax);
            Future<WorldStateDTO> invasion = official.invasions().isEmpty() ? null
                : submit("invasion", () -> warframeInvasionEnrichmentService.enrich(official));
            tasks.add(invasion);
            // 三个赏金来源只补自己的任务，对照同一份官方快照校验列表、身份及轮次。
            List<SyndicateMissionDTO> originals = official.syndicateMissions();
            List<SyndicateMissionDTO> merged = new ArrayList<>(originals);
            boolean changed = false;
            for (WorldStateDTO extra : List.of(await(bounty, official, deadline, "bounty"),
                await(camps, official, deadline, "camps"), await(fornax, official, deadline, "fornax"))) {
                if (extra == official || extra.syndicateMissions().size() != originals.size())
                    continue;
                for (int i = 0; i < originals.size(); i++) {
                    SyndicateMissionDTO original = originals.get(i);
                    SyndicateMissionDTO replacement = extra.syndicateMissions().get(i);
                    if (original != null && replacement != null && replacement != original && merged.get(i) == original
                        && Objects.equals(original.id(), replacement.id())
                        && Objects.equals(original.syndicate(), replacement.syndicate())
                        && Objects.equals(original.activation(), replacement.activation())
                        && Objects.equals(original.expiry(), replacement.expiry())
                        && Objects.equals(original.seed(), replacement.seed())) {
                        merged.set(i, replacement);
                        changed = true;
                    }
                }
            }
            WorldStateDTO updated = changed ? official.withSyndicateMissions(merged) : official;
            WorldStateDTO extra = await(invasion, official, deadline, "invasion");
            return extra == official ? updated : updated.withInvasions(extra.invasions());
        } finally {
            for (Future<WorldStateDTO> task : tasks)
                if (task != null && !task.isDone())
                    task.cancel(true);
        }
    }

    /** 上一轮任务未退出时跳过饱和的补充源，不能让刷新线程接手网络请求。 */
    private Future<WorldStateDTO> submit(String section, Supplier<WorldStateDTO> loader) {
        if (runningSources.contains(section)) {
            BotMetrics.event(meterRegistry, section + ".busy");
            return null;
        }
        try {
            return supplementExecutor.submit(() -> {
                // 取消发生在任务开始前时不会进入此处，也不会留下未释放的标记。
                if (!runningSources.add(section))
                    return null;
                long started = System.nanoTime();
                try {
                    return loader.get();
                } finally {
                    runningSources.remove(section);
                    BotMetrics.duration(meterRegistry, section, System.nanoTime() - started);
                }
            });
        } catch (TaskRejectedException rejected) {
            BotMetrics.event(meterRegistry, section + ".rejected");
            log.warn("世界状态分区 {} 补充任务被拒绝，保留本轮官方结果", section, rejected);
            return null;
        }
    }

    /** 预算用尽仍可接收已完成分区。刷新本身被中断时保留中断语义。 */
    private WorldStateDTO await(Future<WorldStateDTO> task, WorldStateDTO official, long deadline, String section) {
        if (task == null)
            return official;
        try {
            long remaining = Math.max(0, deadline - System.nanoTime());
            return Objects.requireNonNullElse(task.get(remaining, TimeUnit.NANOSECONDS), official);
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            throw new SystemException(WarframeManagementErrorCode.WORLD_STATE_REFRESH_FAILED, "等待世界状态补充时被中断",
                interrupted);
        } catch (TimeoutException | CancellationException | ExecutionException failure) {
            BotMetrics.event(meterRegistry, section + (failure instanceof TimeoutException ? ".timeout" : ".failed"));
            log.warn("世界状态分区 {} 补充失败，保留本轮官方结果", section, failure);
            return official;
        }
    }
}
