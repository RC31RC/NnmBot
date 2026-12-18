package com.nnm.bot.admin.schedule.system;

import static com.nnm.bot.admin.config.PerformanceProperties.REPORT_SECONDS;

import com.nnm.bot.admin.service.system.PerformanceMonitorService;
import jakarta.annotation.Resource;
import java.util.concurrent.TimeUnit;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** 所有应用节点各自上报，不能由集群选举出单一执行者。 */
@Component
public class PerformanceSnapshotTask {
    /** 仅写入监控快照。 */
    @Resource
    private PerformanceMonitorService performanceMonitorService;

    /** 完成本轮再延时，慢请求不会堆积新的采样任务。 */
    @Scheduled(scheduler = "performanceScheduler", initialDelay = REPORT_SECONDS, fixedDelay = REPORT_SECONDS,
        timeUnit = TimeUnit.SECONDS)
    public void publish() {
        performanceMonitorService.publish();
    }
}
