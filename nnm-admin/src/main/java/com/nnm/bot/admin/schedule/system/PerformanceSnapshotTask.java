package com.nnm.bot.admin.schedule.system;

import com.nnm.bot.admin.service.system.PerformanceMonitorService;
import jakarta.annotation.Resource;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** 所有应用节点各自上报，不能由集群选举出单一执行者。 */
@Component
public class PerformanceSnapshotTask {
    /** 仅写入监控快照。 */
    @Resource
    private PerformanceMonitorService performanceMonitor;

    /** 完成本轮再延时，慢请求不会堆积新的采样任务。 */
    @Scheduled(scheduler = "performanceScheduler", fixedDelayString = "#{@performanceProperties.interval}",
        initialDelayString = "#{@performanceProperties.interval}")
    public void publish() {
        performanceMonitor.publish();
    }
}
