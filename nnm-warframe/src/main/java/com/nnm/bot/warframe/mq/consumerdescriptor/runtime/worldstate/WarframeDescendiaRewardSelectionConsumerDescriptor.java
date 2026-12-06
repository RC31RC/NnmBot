package com.nnm.bot.warframe.mq.consumerdescriptor.runtime.worldstate;

import io.github.rdt.consistency.InboxMode;
import io.github.rdt.queue.ConsumerDescriptor;
import io.github.rdt.queue.QueueOptions;
import java.time.Duration;

/** 沉沦之地确认广播的本地消费策略。 */
public final class WarframeDescendiaRewardSelectionConsumerDescriptor extends ConsumerDescriptor {
    /** 消费者分组。 */
    public static final String GROUP = "warframe-descendia-reward-selection";

    /**
     * 提供管理界面中的任务展示名。
     *
     * @return 管理界面中的任务展示名
     */
    @Override
    public String displayName() {
        return "Warframe 沉沦之地奖励确认广播";
    }

    /**
     * 提供消费者可并行处理的任务数。
     *
     * @return 消费者可并行处理的任务数
     */
    @Override
    public int concurrency() {
        return 1;
    }

    /**
     * 提供消费者的幂等收件箱配置。
     *
     * @return 消费者的幂等收件箱配置
     */
    @Override
    public InboxMode inbox() {
        return InboxMode.DISABLED;
    }

    /**
     * 提供当前场景生效的执行选项。
     *
     * @return 当前场景生效的执行选项
     */
    @Override
    public QueueOptions options() {
        return QueueOptions.builder().maxAttempts(3).retryDelay(Duration.ofSeconds(1))
            .visibilityTimeout(Duration.ofSeconds(5)).build();
    }
}
