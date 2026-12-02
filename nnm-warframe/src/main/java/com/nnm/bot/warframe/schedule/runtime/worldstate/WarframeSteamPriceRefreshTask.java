package com.nnm.bot.warframe.schedule.runtime.worldstate;

import com.nnm.bot.warframe.runtime.cache.worldstate.WorldStateRuntimeSnapshot;
import com.nnm.bot.warframe.runtime.event.worldstate.WorldStateUpdatedEvent;
import com.nnm.bot.warframe.runtime.service.worldstate.WarframeSteamPriceService;
import com.nnm.bot.warframe.runtime.service.worldstate.WarframeWorldStateService;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.event.EventListener;
import org.springframework.core.task.TaskRejectedException;
import org.springframework.scheduling.TaskScheduler;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** 存在官方促销时定期刷新本机 Steam 报价，独立于世界状态采集。 */
@Slf4j
@Component
public class WarframeSteamPriceRefreshTask {
    /** 判断当前实例是否有促销条目需要价格展示。 */
    @Resource
    private WarframeWorldStateService worldStateService;
    /** 按成功快照的年龄判断是否需要实际发出请求。 */
    @Resource
    private WarframeSteamPriceService prices;
    /** 在世界状态发布后独立调度首次取价，复用应用现有的调度器。 */
    @Resource(name = "taskScheduler")
    private TaskScheduler scheduler;

    /**
     * 首次出现促销时立即安排报价采集，世界状态发布线程继续处理本次刷新。
     *
     * @param event 新发布的世界状态与之前的快照
     */
    @EventListener
    public void onWorldStateUpdated(WorldStateUpdatedEvent event) {
        if (event.current().flashSales().isEmpty()
            || event.previous() != null && !event.previous().flashSales().isEmpty()) {
            return;
        }
        try {
            scheduler.schedule(this::refresh, event.observedAt());
        } catch (TaskRejectedException unavailable) {
            log.debug("Steam 报价预热未能排入调度器，等待定时刷新", unavailable);
        }
    }

    /** 有促销快照时检查 Steam 报价是否到期。 */
    @Scheduled(initialDelayString = "#{@warframeSteamItemStoreProperties.retryInterval.toString()}",
        fixedDelayString = "#{@warframeSteamItemStoreProperties.retryInterval.toString()}")
    public void refresh() {
        WorldStateRuntimeSnapshot snapshot = worldStateService.getCurrentSnapshot();
        if (snapshot != null && !snapshot.state().flashSales().isEmpty())
            prices.refreshIfDue();
    }
}
