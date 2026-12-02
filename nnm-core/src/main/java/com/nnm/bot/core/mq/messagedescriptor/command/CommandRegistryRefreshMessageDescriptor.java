package com.nnm.bot.core.mq.messagedescriptor.command;

import com.nnm.bot.core.mq.consumerdescriptor.command.CommandRegistryRefreshConsumerDescriptor;
import io.github.rdt.queue.ConsumerDescriptor;
import io.github.rdt.queue.MessageDescriptor;
import io.github.rdt.queue.QueueMode;
import java.util.UUID;

/** 命令配置变更广播的主题和投递模式。 */
public abstract class CommandRegistryRefreshMessageDescriptor extends MessageDescriptor<UUID> {
    public static final String TOPIC = "bot-command-registry-refresh";

    protected CommandRegistryRefreshMessageDescriptor() {}

    /** @param changeId 已提交变更的唯一标识 */
    protected CommandRegistryRefreshMessageDescriptor(UUID changeId) {
        super(changeId);
    }

    @Override
    public String topic() {
        return TOPIC;
    }

    @Override
    public QueueMode mode() {
        return QueueMode.RELIABLE_BROADCAST;
    }

    @Override
    public ConsumerDescriptor consumer(String group) {
        return new CommandRegistryRefreshConsumerDescriptor();
    }
}
