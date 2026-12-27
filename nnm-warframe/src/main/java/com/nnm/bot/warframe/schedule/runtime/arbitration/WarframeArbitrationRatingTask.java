package com.nnm.bot.warframe.schedule.runtime.arbitration;

import com.nnm.bot.warframe.runtime.service.arbitration.WarframeArbitrationRatingService;
import io.github.rdt.schedule.RdtScheduledTask;
import io.github.rdt.schedule.ScheduleDefinitionChangePolicy;
import io.github.rdt.schedule.ScheduleMisfirePolicy;
import io.github.rdt.schedule.ScheduleOptions;
import io.github.rdt.schedule.TaskDescriptor;
import io.github.rdt.spring.annotation.RdtScheduled;
import jakarta.annotation.Resource;
import java.time.Duration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;

import static com.nnm.bot.warframe.runtime.constant.ArbitrationConstants.RATING_CRON;
import static com.nnm.bot.warframe.runtime.constant.ArbitrationConstants.RATING_ZONE;

/** 全集群只认领一次战绩采集，独立于本地排期刷新和紫卡采样。 */
@ConditionalOnProperty(prefix = "warframe.pull.arbitration-ratings", name = "enabled", matchIfMissing = true)
@RdtScheduled(id = "warframe-arbitration-ratings", cron = RATING_CRON, zone = RATING_ZONE, startupDelay = "30s")
public class WarframeArbitrationRatingTask implements RdtScheduledTask {
    /** 同一采集入口处理每日触发和启动补采。 */
    @Resource
    private WarframeArbitrationRatingService warframeArbitrationRatingService;

    /** 允许首次补齐历史窗口，中断后延迟重试，避免连续访问故障来源。 */
    @Override
    public TaskDescriptor descriptor() {
        return new TaskDescriptor() {
            /** @return 管理端显示的采集任务名称。 */
            @Override
            public String displayName() {
                return "仲裁战绩与效率评级";
            }

            /** @return 有界执行和失败重试策略。 */
            @Override
            public ScheduleOptions options() {
                return ScheduleOptions.builder().executionTimeout(Duration.ofHours(2)).maxAttempts(3)
                    .retryDelay(Duration.ofMinutes(10)).maxRetryDelay(Duration.ofMinutes(30))
                    .definitionChangePolicy(ScheduleDefinitionChangePolicy.UPDATE)
                    .misfirePolicy(ScheduleMisfirePolicy.FIRE_ONCE).build();
            }
        };
    }

    /** 采集异常交给 RDT，查询继续使用已发布结果。 */
    @Override
    public void execute() throws InterruptedException {
        warframeArbitrationRatingService.refresh();
    }
}
