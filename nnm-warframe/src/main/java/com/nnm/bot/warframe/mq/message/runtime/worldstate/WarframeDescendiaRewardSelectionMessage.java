package com.nnm.bot.warframe.mq.message.runtime.worldstate;

import com.nnm.bot.warframe.mq.messagedescriptor.runtime.worldstate.WarframeDescendiaRewardSelectionMessageDescriptor;
import com.nnm.bot.warframe.runtime.pojo.dto.worldstate.DescendiaRewardSelectionDTO;

/** 沉沦之地人工奖励确认广播消息。 */
public final class WarframeDescendiaRewardSelectionMessage extends WarframeDescendiaRewardSelectionMessageDescriptor {
    /** 创建空消息，供 RDT 反序列化。 */
    public WarframeDescendiaRewardSelectionMessage() {}

    /**
     * @param payload 当前周、楼层、难度和奖励选项。
     */
    public WarframeDescendiaRewardSelectionMessage(DescendiaRewardSelectionDTO payload) {
        super(payload);
    }
}
