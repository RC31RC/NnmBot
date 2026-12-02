package com.nnm.bot.core.mq.consumerdescriptor.command;

import io.github.rdt.consistency.InboxMode;
import io.github.rdt.queue.ConsumerDescriptor;
import io.github.rdt.queue.QueueOptions;
import java.time.Duration;

/** 单实例串行重载命令快照，重复通知允许安全地再次读库。 */
public final class CommandRegistryRefreshConsumerDescriptor extends ConsumerDescriptor {
    public static final String GROUP = "bot-command-registry";

    @Override
    public String displayName() {
        return "机器人命令配置刷新";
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
            .visibilityTimeout(Duration.ofSeconds(30)).build();
    }
}
