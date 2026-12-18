package com.nnm.bot.core.mq.consumer.topology;

import com.nnm.bot.core.mq.message.topology.BotTopologyRefreshMessage;

import com.nnm.bot.core.channel.topology.BotTopologyStore;
import com.nnm.bot.core.mq.messagedescriptor.topology.BotTopologyRefreshMessageDescriptor;
import com.nnm.bot.core.mq.consumerdescriptor.topology.BotTopologyRefreshConsumerDescriptor;
import io.github.rdt.queue.RdtMessageConsumer;
import io.github.rdt.spring.annotation.RdtQueueListener;
import com.nnm.bot.core.plugin.response.CommandTemplateCache;
import jakarta.annotation.Resource;

/** 接收集群拓扑版本广播并触发本节点快照刷新。 */
@RdtQueueListener(topic = BotTopologyRefreshMessageDescriptor.TOPIC, group = BotTopologyRefreshConsumerDescriptor.GROUP)
public class BotTopologyRefreshConsumer implements RdtMessageConsumer<BotTopologyRefreshMessage> {
    /** 配置提交或收到跨节点广播后切换模板缓存版本。 */
    @Resource
    private CommandTemplateCache commandTemplateCache;
    @Resource
    private BotTopologyStore botTopologyStore;

    /**
     * 接收机器人拓扑刷新事件并交给对应的业务处理。
     *
     * @param message 消息
     */
    @Override
    public void consume(BotTopologyRefreshMessage message) {
        if (BotTopologyRefreshMessage.TEMPLATES.equals(message.payload()))
            commandTemplateCache.refresh();
        else
            botTopologyStore.refreshIfChanged(message.payload());
    }
}
