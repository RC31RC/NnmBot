package com.nnm.bot.core.mq.consumer.topology;

import com.nnm.bot.core.channel.topology.BotTopologyStore;
import com.nnm.bot.core.mq.consumerdescriptor.topology.BotTopologyRefreshConsumerDescriptor;
import com.nnm.bot.core.mq.message.topology.BotTopologyRefreshMessage;
import com.nnm.bot.core.mq.messagedescriptor.topology.BotTopologyRefreshMessageDescriptor;
import com.nnm.bot.core.plugin.response.CommandTemplateCache;
import io.github.rdt.queue.RdtMessageConsumer;
import io.github.rdt.spring.annotation.RdtQueueListener;
import jakarta.annotation.Resource;

/** 区分模板主题变更与群组拓扑变更，分别刷新本机缓存。 */
@RdtQueueListener(topic = BotTopologyRefreshMessageDescriptor.TOPIC, group = BotTopologyRefreshConsumerDescriptor.GROUP)
public class BotTopologyRefreshConsumer implements RdtMessageConsumer<BotTopologyRefreshMessage> {
    /** 跨节点通知只刷新指定主题。 */
    @Resource
    private CommandTemplateCache commandTemplateCache;
    /** 群组和渠道变更沿用原有拓扑校验。 */
    @Resource
    private BotTopologyStore botTopologyStore;

    /**
     * 接收机器人拓扑刷新事件并交给对应的业务处理。
     *
     * @param message 消息
     */
    @Override
    public void consume(BotTopologyRefreshMessage message) {
        Long themeId = message.templateThemeId();
        if (themeId != null) {
            commandTemplateCache.refreshTheme(themeId);
        } else {
            botTopologyStore.refreshIfChanged(message.payload());
        }
    }
}
