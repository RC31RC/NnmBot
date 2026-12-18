package com.nnm.bot.warframe.schedule.runtime.worldstate;

import com.nnm.bot.warframe.runtime.pojo.dto.worldstate.WorldStateDTO;
import com.nnm.bot.warframe.runtime.service.worldstate.WarframeWorldStateService;
import jakarta.annotation.Resource;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Objects;
import java.util.stream.Stream;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** 在每个实例中定时刷新本地世界状态快照，失败交由调度框架记录。 */
@Component
public class WorldStatePollingTask {
    /** 进度变化和新增任务无法通过已知截止时间预测。 */
    private static final Duration PERIODIC_REFRESH = Duration.ofMinutes(2);
    /** 多个任务密集到期时合并请求。 */
    private static final Duration MIN_INTERVAL = Duration.ofSeconds(30);
    /** 固定延迟任务串行推进，本地检查不访问上游。 */
    private Instant nextRefresh = Instant.MIN;

    /** 使用和业务查询一致的时钟判断轮换。 */
    @Resource
    private Clock warframeClock;
    /** 管理本实例的世界状态快照。 */
    @Resource
    private WarframeWorldStateService warframeWorldStateService;

    /**
     * 拉取并发布本实例的最新世界状态；失败直接抛出，保留服务中上次成功的快照。
     */
    @Scheduled(scheduler = "refreshScheduler", initialDelayString = "0s", fixedDelayString = "10s")
    public void refreshWorldState() {
        Instant start = warframeClock.instant();
        if (start.isBefore(nextRefresh))
            return;
        // 先设置失败退避，避免断网时每次本地检查都重试。
        nextRefresh = start.plus(PERIODIC_REFRESH);
        WorldStateDTO state = warframeWorldStateService.refresh();
        Instant now = warframeClock.instant();
        Instant periodic = now.plus(PERIODIC_REFRESH);
        Instant earliest = now.plus(MIN_INTERVAL);
        Instant deadline = Stream
            .of(state.allActiveMissions().stream().map(WorldStateDTO.ActiveMissionDTO::expiry),
                state.alerts().stream().map(WorldStateDTO.AlertDTO::expiry),
                state.syndicateMissions().stream().map(WorldStateDTO.SyndicateMissionDTO::expiry),
                state.dailyDeals().stream().map(WorldStateDTO.DailyDealDTO::expiry),
                state.flashSales().stream().map(WorldStateDTO.FlashSaleDTO::expiry),
                state.events().stream().map(WorldStateDTO.WorldEventDTO::expiry),
                state.globalUpgrades().stream().map(WorldStateDTO.GlobalUpgradeDTO::expiry),
                state.allSorties().stream().map(WorldStateDTO.SortieDTO::expiry),
                state.archonHunts().stream().map(WorldStateDTO.SortieDTO::expiry))
            .flatMap(stream -> stream).filter(Objects::nonNull)
            .filter(end -> end.isAfter(start) && end.isBefore(periodic)).min(Instant::compareTo).orElse(periodic);
        nextRefresh = deadline.isBefore(earliest) ? earliest : deadline;
    }
}
