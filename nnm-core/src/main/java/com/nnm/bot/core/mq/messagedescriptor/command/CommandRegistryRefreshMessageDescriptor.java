package com.nnm.bot.core.mq.messagedescriptor.command;

import com.nnm.bot.core.mq.consumerdescriptor.command.CommandRegistryRefreshConsumerDescriptor;
import io.github.rdt.queue.ConsumerDescriptor;
import io.github.rdt.queue.MessageDescriptor;
import io.github.rdt.queue.QueueMode;
import java.util.UUID;

/** 命令配置变更广播的主题和投递模式。 */
public abstract class CommandRegistryRefreshMessageDescriptor extends MessageDescriptor<UUID> {
    public static final String TOPIC = "bot-command-registry-refresh";

    /** 初始化命令注册表刷新消息描述符持有的状态与依赖。 */
    protected CommandRegistryRefreshMessageDescriptor() {}

    /** @param changeId 已提交变更的唯一标识 */
    protected CommandRegistryRefreshMessageDescriptor(UUID changeId) {
        super(changeId);
    }

    /**
     * 提供发布和订阅使用的消息主题。
     *
     * @return 发布和订阅使用的消息主题
     */
    @Override
    public String topic() {
        return TOPIC;
    }

    /**
     * 提供该消息主题使用的传输模式。
     *
     * @return 该消息主题使用的传输模式
     */
    @Override
    public QueueMode mode() {
        return QueueMode.RELIABLE_BROADCAST;
    }

    /**
     * 提供处理该主题的消费描述符。
     *
     * @param group 组
     * @return 处理该主题的消费描述符
     */
    @Override
    public ConsumerDescriptor consumer(String group) {
        return new CommandRegistryRefreshConsumerDescriptor();
    }
}
