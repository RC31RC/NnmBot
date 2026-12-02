package com.nnm.bot.warframe.mq.message.runtime.vendor;

import com.nnm.bot.warframe.mq.messagedescriptor.runtime.vendor.WarframeVendorObservationMessageDescriptor;
import com.nnm.bot.warframe.runtime.pojo.dto.vendor.WarframeVendorObservationDTO;

/** 玄骸武器人工确认广播消息。 */
public final class WarframeVendorObservationMessage extends WarframeVendorObservationMessageDescriptor {
    /** 创建空消息，供 RDT 反序列化。 */
    public WarframeVendorObservationMessage() {}

    /**
     * @param payload 当前商人、轮次、武器和元素确认值。
     */
    public WarframeVendorObservationMessage(WarframeVendorObservationDTO payload) {
        super(payload);
    }
}
