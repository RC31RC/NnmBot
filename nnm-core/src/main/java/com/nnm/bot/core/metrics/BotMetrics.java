package com.nnm.bot.core.metrics;

import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import java.time.Duration;
import java.util.concurrent.TimeUnit;

/** 仅记录固定阶段和结果标签，避免群号、命令参数和图片地址形成高基数维度。 */
public final class BotMetrics {
    public static final String STAGE = "nnm.bot.stage";
    public static final String EVENT = "nnm.bot.event";

    /** 只提供无状态的指标记录方法。 */
    private BotMetrics() {}

    /** 耗时使用单调时钟。分位数按五分钟滚动窗口近似统计。 */
    public static void duration(MeterRegistry meterRegistry, String stage, long nanos) {
        if (meterRegistry != null)
            Timer.builder(STAGE).tag("stage", stage).publishPercentiles(0.5, 0.95, 0.99)
                .distributionStatisticExpiry(Duration.ofMinutes(1)).distributionStatisticBufferLength(5)
                .register(meterRegistry).record(nanos, TimeUnit.NANOSECONDS);
    }

    /** 统计缓存命中、回源、并发合并以及降级事件。 */
    public static void event(MeterRegistry meterRegistry, String event) {
        if (meterRegistry != null)
            meterRegistry.counter(EVENT, "event", event).increment();
    }
}
