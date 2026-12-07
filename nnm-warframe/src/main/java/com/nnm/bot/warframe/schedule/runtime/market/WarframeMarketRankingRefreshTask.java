package com.nnm.bot.warframe.schedule.runtime.market;

import com.nnm.bot.warframe.runtime.service.market.WarframeRankingService;
import io.github.rdt.schedule.RdtScheduledTask;
import io.github.rdt.schedule.ScheduleDefinitionChangePolicy;
import io.github.rdt.schedule.ScheduleMisfirePolicy;
import io.github.rdt.schedule.ScheduleOptions;
import io.github.rdt.schedule.TaskDescriptor;
import io.github.rdt.spring.annotation.RdtScheduled;
import jakarta.annotation.Resource;
import java.time.Duration;

/** 定时按集群单实例轮转商品目录，命令执行时使用已采好的价格。 */
@RdtScheduled(id = "warframe-market-ranking-refresh", cron = "0 15 8 * * *", zone = "Asia/Shanghai", startupDelay = "30s")
public class WarframeMarketRankingRefreshTask implements RdtScheduledTask {
    private static final Duration BATCH_TIMEOUT = Duration.ofHours(3);

    /** 负责按请求预算采集并更新市场行情。 */
    @Resource
    private WarframeRankingService warframeRankingService;

    /** 在 UTC 日统计关闭后每日执行，离线错过时只补一轮。 */
    @Override
    public TaskDescriptor descriptor() {
        return new TaskDescriptor() {
            /** @return 调度列表中的任务名称。 */
            @Override
            public String displayName() {
                return "市场价格排行榜采样";
            }

            /** @return 单批次的时长和更新策略。 */
            @Override
            public ScheduleOptions options() {
                return ScheduleOptions.builder().executionTimeout(BATCH_TIMEOUT).maxAttempts(1)
                    .definitionChangePolicy(ScheduleDefinitionChangePolicy.UPDATE)
                    .misfirePolicy(ScheduleMisfirePolicy.FIRE_ONCE).build();
            }
        };
    }

    /** 采样已到期的价格统计，当前统计窗口已有结果的商品直接复用。 */
    @Override
    public void execute() throws InterruptedException {
        warframeRankingService.refreshMarketPrices();
    }

}
