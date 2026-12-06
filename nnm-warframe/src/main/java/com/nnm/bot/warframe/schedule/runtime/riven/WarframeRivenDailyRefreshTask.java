package com.nnm.bot.warframe.schedule.runtime.riven;

import com.nnm.bot.warframe.runtime.config.riven.WarframeRivenMarketProperties;
import com.nnm.bot.warframe.runtime.service.riven.WarframeRivenDailyRefreshService;
import io.github.rdt.schedule.RdtShardedScheduledTask;
import io.github.rdt.schedule.ScheduleDefinitionChangePolicy;
import io.github.rdt.schedule.ScheduleOptions;
import io.github.rdt.schedule.TaskDescriptor;
import io.github.rdt.schedule.TaskExecutionContext;
import io.github.rdt.schedule.TaskShard;
import io.github.rdt.spring.annotation.RdtScheduled;
import jakarta.annotation.Resource;
import java.time.Duration;

import static com.nnm.bot.warframe.runtime.constant.WarframeMarketConstants.MARKET_HISTORY_ZONE_ID;
import static com.nnm.bot.warframe.runtime.constant.WarframeRivenRefreshConstants.DAILY_CRON;
import static com.nnm.bot.warframe.runtime.constant.WarframeRivenRefreshConstants.TASK_ID;

/** 每天北京时间凌晨四点刷新紫卡资料，并在分片变化时接续已开始的日刷新。 */
//@RdtScheduled(id = TASK_ID, cron = DAILY_CRON, zone = MARKET_HISTORY_ZONE_ID,
//    cronEnabled = "${warframe.pull.riven-market.daily-refresh-enabled:true}")
public class WarframeRivenDailyRefreshTask implements RdtShardedScheduledTask {

    private static final Duration MAX_REFRESH_DURATION = Duration.ofDays(1);

    /** 执行与接续日刷新。 */
    @Resource
    private WarframeRivenDailyRefreshService warframeRivenDailyRefreshService;
    /** 单独控制凌晨刷新。 */
    @Resource
    private WarframeRivenMarketProperties warframeRivenMarketProperties;

    /** @return 紫卡日刷新在 RDT 的展示信息和执行上限 */
    @Override
    public TaskDescriptor descriptor() {
        return new TaskDescriptor() {
            /** @return RDT 管理端使用的紫卡任务名称 */
            @Override
            public String displayName() {
                return "紫卡每日市场与推荐资料";
            }

            /** @return 允许单日长任务自行记录和补做缺项的调度策略 */
            @Override
            public ScheduleOptions options() {
                return ScheduleOptions.builder().maxAttempts(1)
                    .definitionChangePolicy(ScheduleDefinitionChangePolicy.UPDATE)
                    .executionTimeout(MAX_REFRESH_DURATION).build();
            }
        };
    }

    /**
     * 执行本轮分片内的日刷新。
     *
     * @param taskShard 当前实例持有的武器分片
     * @param taskExecutionContext RDT 发放的分片执行权限
     * @throws InterruptedException 执行超时或关闭时停止等待
     */
    @Override
    public void executeShard(TaskShard taskShard, TaskExecutionContext taskExecutionContext)
        throws InterruptedException {
        warframeRivenDailyRefreshService.refreshDaily(taskShard, taskExecutionContext);
    }

    /**
     * 恢复已开始的日刷新，供在线实例变化后的分片接管使用。
     *
     * @param taskShard 重新分配后的武器分片
     * @param taskExecutionContext RDT 发放的新执行权限
     * @throws InterruptedException 执行超时或关闭时停止等待
     */
    @Override
    public void reconcileShard(TaskShard taskShard, TaskExecutionContext taskExecutionContext)
        throws InterruptedException {
        if (warframeRivenMarketProperties.isDailyRefreshEnabled()
            && warframeRivenDailyRefreshService.currentRoundStarted()) {
            warframeRivenDailyRefreshService.refreshDaily(taskShard, taskExecutionContext);
        }
    }
}
