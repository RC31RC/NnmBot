package com.nnm.bot.warframe.mq.consumerdescriptor.runtime.vendor;

import io.github.rdt.consistency.InboxMode;
import io.github.rdt.queue.ConsumerDescriptor;
import io.github.rdt.queue.QueueOptions;
import java.time.Duration;

/** 玄骸武器确认广播的本地消费策略。 */
public final class WarframeVendorObservationConsumerDescriptor extends ConsumerDescriptor {
    /** 消费者分组。 */
    public static final String GROUP = "warframe-vendor-observation";

    @Override
    public String displayName() {
        return "Warframe 玄骸武器确认广播";
    }

    @Override
    public int concurrency() {
        return 1;
    }

    @Override
    public InboxMode inbox() {
        return InboxMode.DISABLED;
    }

    @Override
    public QueueOptions options() {
        return QueueOptions.builder().maxAttempts(3).retryDelay(Duration.ofSeconds(1))
            .visibilityTimeout(Duration.ofSeconds(5)).build();
    }
}
