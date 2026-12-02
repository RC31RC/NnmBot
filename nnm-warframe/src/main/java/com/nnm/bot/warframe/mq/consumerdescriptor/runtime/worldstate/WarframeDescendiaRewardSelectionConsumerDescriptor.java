package com.nnm.bot.warframe.mq.consumerdescriptor.runtime.worldstate;

import io.github.rdt.consistency.InboxMode;
import io.github.rdt.queue.ConsumerDescriptor;
import io.github.rdt.queue.QueueOptions;
import java.time.Duration;

/** 沉沦之地确认广播的本地消费策略。 */
public final class WarframeDescendiaRewardSelectionConsumerDescriptor extends ConsumerDescriptor {
    /** 消费者分组。 */
    public static final String GROUP = "warframe-descendia-reward-selection";

    @Override
    public String displayName() {
        return "Warframe 沉沦之地奖励确认广播";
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
