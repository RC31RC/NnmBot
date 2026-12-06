package com.nnm.bot.core.mq.consumerdescriptor.topology;

import io.github.rdt.consistency.InboxMode;
import io.github.rdt.queue.ConsumerDescriptor;
import io.github.rdt.queue.QueueOptions;
import java.time.Duration;

/** 本地消费并发与重试策略，不接受消息载荷覆盖。 */
public final class BotTopologyRefreshConsumerDescriptor extends ConsumerDescriptor {
    public static final String GROUP = "bot-topology";

    /**
     * 提供管理界面中的任务展示名。
     *
     * @return 管理界面中的任务展示名
     */
    @Override
    public String displayName() {
        return "机器人拓扑刷新";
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
