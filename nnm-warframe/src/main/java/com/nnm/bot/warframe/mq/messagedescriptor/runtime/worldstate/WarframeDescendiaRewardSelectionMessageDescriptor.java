package com.nnm.bot.warframe.mq.messagedescriptor.runtime.worldstate;

import com.nnm.bot.warframe.mq.consumerdescriptor.runtime.worldstate.WarframeDescendiaRewardSelectionConsumerDescriptor;
import com.nnm.bot.warframe.runtime.pojo.dto.worldstate.DescendiaRewardSelectionDTO;
import io.github.rdt.queue.ConsumerDescriptor;
import io.github.rdt.queue.MessageDescriptor;
import io.github.rdt.queue.QueueMode;

/** 沉沦之地人工奖励确认的跨实例广播描述。 */
public abstract class WarframeDescendiaRewardSelectionMessageDescriptor
    extends MessageDescriptor<DescendiaRewardSelectionDTO> {
    /** 人工奖励确认广播主题。 */
    public static final String TOPIC = "warframe-descendia-reward-selection";

    /** 创建空描述符，供 RDT 反序列化。 */
    protected WarframeDescendiaRewardSelectionMessageDescriptor() {}

    /**
     * @param payload 当前周、楼层、难度和奖励选项。
     */
    protected WarframeDescendiaRewardSelectionMessageDescriptor(DescendiaRewardSelectionDTO payload) {
        super(payload);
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
        return new WarframeDescendiaRewardSelectionConsumerDescriptor();
    }
}
