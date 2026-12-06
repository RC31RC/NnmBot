package com.nnm.bot.warframe.mq.consumer.runtime.vendor;

import com.nnm.bot.warframe.mq.consumerdescriptor.runtime.vendor.WarframeVendorObservationConsumerDescriptor;
import com.nnm.bot.warframe.mq.message.runtime.vendor.WarframeVendorObservationMessage;
import com.nnm.bot.warframe.mq.messagedescriptor.runtime.vendor.WarframeVendorObservationMessageDescriptor;
import com.nnm.bot.warframe.runtime.service.vendor.WarframeVendorRotationService;
import io.github.rdt.queue.RdtMessageConsumer;
import io.github.rdt.spring.annotation.RdtQueueListener;
import jakarta.annotation.Resource;

/** 将其他实例的玄骸武器确认应用到本地内存快照。 */
@RdtQueueListener(topic = WarframeVendorObservationMessageDescriptor.TOPIC,
    group = WarframeVendorObservationConsumerDescriptor.GROUP)
public class WarframeVendorObservationMessageConsumer implements RdtMessageConsumer<WarframeVendorObservationMessage> {
    /** 应用广播确认但不再次向 RDT 发布。 */
    @Resource
    private WarframeVendorRotationService rotations;

    /**
     * 接收Warframe商人观察记录事件并交给对应的业务处理。
     *
     * @param message 消息
     */
    @Override
    public void consume(WarframeVendorObservationMessage message) {
        rotations.applyRemoteObservation(message.payload());
    }
}
