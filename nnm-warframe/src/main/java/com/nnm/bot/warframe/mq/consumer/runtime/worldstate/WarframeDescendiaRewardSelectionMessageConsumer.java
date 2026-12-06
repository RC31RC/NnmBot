package com.nnm.bot.warframe.mq.consumer.runtime.worldstate;

import com.nnm.bot.warframe.mq.consumerdescriptor.runtime.worldstate.WarframeDescendiaRewardSelectionConsumerDescriptor;
import com.nnm.bot.warframe.mq.message.runtime.worldstate.WarframeDescendiaRewardSelectionMessage;
import com.nnm.bot.warframe.mq.messagedescriptor.runtime.worldstate.WarframeDescendiaRewardSelectionMessageDescriptor;
import com.nnm.bot.warframe.runtime.service.worldstate.WarframeDescendiaService;
import io.github.rdt.queue.RdtMessageConsumer;
import io.github.rdt.spring.annotation.RdtQueueListener;
import jakarta.annotation.Resource;

/** 将其他实例的沉沦之地奖励确认应用到本地内存快照。 */
@RdtQueueListener(topic = WarframeDescendiaRewardSelectionMessageDescriptor.TOPIC,
    group = WarframeDescendiaRewardSelectionConsumerDescriptor.GROUP)
public class WarframeDescendiaRewardSelectionMessageConsumer
    implements RdtMessageConsumer<WarframeDescendiaRewardSelectionMessage> {
    /** 应用广播确认但不再次向 RDT 发布。 */
    @Resource
    private WarframeDescendiaService descendia;

    /**
     * 接收Warframe沉沦之地奖励选项事件并交给对应的业务处理。
     *
     * @param message 消息
     */
    @Override
    public void consume(WarframeDescendiaRewardSelectionMessage message) {
        descendia.applyRemoteSelection(message.payload());
    }
}
