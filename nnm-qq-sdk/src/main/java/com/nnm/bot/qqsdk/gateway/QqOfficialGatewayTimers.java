package com.nnm.bot.qqsdk.gateway;

import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;

/** Gateway 所需的单次及固定频率定时任务，由调用方管理定时器生命周期。 */
public record QqOfficialGatewayTimers(Once once, Periodic periodic) {
    /**
     * 使用调用方已有的 JDK 调度器。
     *
     * @param scheduledExecutorService 定时器
     * @return Gateway 定时任务入口
     */
    public static QqOfficialGatewayTimers using(ScheduledExecutorService scheduledExecutorService) {
        return new QqOfficialGatewayTimers(
            (task, at) -> scheduledExecutorService.schedule(task,
                Math.max(0, Duration.between(Instant.now(), at).toMillis()), TimeUnit.MILLISECONDS),
            (task, interval) -> scheduledExecutorService.scheduleAtFixedRate(task, 0, interval.toMillis(),
                TimeUnit.MILLISECONDS));
    }

    /** 在指定时刻安排一次任务。 */
    @FunctionalInterface
    public interface Once {
        /**
         * 返回调度。
         *
         * @param task 任务
         * @param at 本次操作对应的时刻
         * @return 已调度{@code Future}
         */
        ScheduledFuture<?> schedule(Runnable task, Instant at);
    }

    /** 立即开始以固定频率运行任务。 */
    @FunctionalInterface
    public interface Periodic {
        /**
         * 返回调度。
         *
         * @param task 任务
         * @param interval 连续执行之间的时间间隔
         * @return 已调度{@code Future}
         */
        ScheduledFuture<?> schedule(Runnable task, Duration interval);
    }
}
