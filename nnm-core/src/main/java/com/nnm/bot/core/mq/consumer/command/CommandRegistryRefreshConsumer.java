package com.nnm.bot.core.mq.consumer.command;

import com.nnm.bot.core.mq.consumerdescriptor.command.CommandRegistryRefreshConsumerDescriptor;
import com.nnm.bot.core.mq.message.command.CommandRegistryRefreshMessage;
import com.nnm.bot.core.mq.messagedescriptor.command.CommandRegistryRefreshMessageDescriptor;
import com.nnm.bot.core.plugin.registry.CommandRegistry;
import io.github.rdt.queue.RdtMessageConsumer;
import io.github.rdt.spring.annotation.RdtQueueListener;
import jakarta.annotation.Resource;

/** 收到失效通知后加载当前数据库配置，乱序消息也只能读到当前状态。 */
@RdtQueueListener(topic = CommandRegistryRefreshMessageDescriptor.TOPIC,
    group = CommandRegistryRefreshConsumerDescriptor.GROUP)
public class CommandRegistryRefreshConsumer implements RdtMessageConsumer<CommandRegistryRefreshMessage> {
    @Resource
    private CommandRegistry commandRegistry;

    /**
     * 接收命令注册表刷新事件并交给对应的业务处理。
     *
     * @param message 消息
     */
    @Override
    public void consume(CommandRegistryRefreshMessage message) {
        commandRegistry.refresh();
    }
}
