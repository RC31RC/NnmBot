package com.nnm.bot.warframe.mq.messagedescriptor.runtime.vendor;

import com.nnm.bot.warframe.mq.consumerdescriptor.runtime.vendor.WarframeVendorObservationConsumerDescriptor;
import com.nnm.bot.warframe.runtime.pojo.dto.vendor.WarframeVendorObservationDTO;
import io.github.rdt.queue.ConsumerDescriptor;
import io.github.rdt.queue.MessageDescriptor;
import io.github.rdt.queue.QueueMode;

/** 玄骸武器人工确认的跨实例广播描述。 */
public abstract class WarframeVendorObservationMessageDescriptor
    extends MessageDescriptor<WarframeVendorObservationDTO> {
    /** 人工确认广播主题。 */
    public static final String TOPIC = "warframe-vendor-observation";

    /** 创建空描述符，供 RDT 反序列化。 */
    protected WarframeVendorObservationMessageDescriptor() {}

    /**
     * @param payload 当前商人、轮次、武器和元素确认值。
     */
    protected WarframeVendorObservationMessageDescriptor(WarframeVendorObservationDTO payload) {
        super(payload);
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
        return new WarframeVendorObservationConsumerDescriptor();
    }
}
