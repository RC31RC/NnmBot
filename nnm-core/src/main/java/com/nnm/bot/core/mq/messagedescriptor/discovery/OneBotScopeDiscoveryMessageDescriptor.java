package com.nnm.bot.core.mq.messagedescriptor.discovery;

import com.nnm.bot.core.mq.consumerdescriptor.discovery.OneBotScopeDiscoveryConsumerDescriptor;
import com.nnm.bot.core.mq.message.discovery.OneBotScopeDiscoveryDTO;
import io.github.rdt.queue.ConsumerDescriptor;
import io.github.rdt.queue.MessageDescriptor;
import io.github.rdt.queue.QueueMode;

/** 主题与投递模式不依赖消息载荷或远端元数据。 */
public abstract class OneBotScopeDiscoveryMessageDescriptor extends MessageDescriptor<OneBotScopeDiscoveryDTO> {
    public static final String TOPIC = "onebot-scope-discovery";

    /** 初始化OneBot作用域发现消息描述符持有的状态与依赖。 */
    protected OneBotScopeDiscoveryMessageDescriptor() {}

    /**
     * 初始化OneBot作用域发现消息描述符持有的状态与依赖。
     *
     * @param payload 载荷
     */
    protected OneBotScopeDiscoveryMessageDescriptor(OneBotScopeDiscoveryDTO payload) {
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
        return new OneBotScopeDiscoveryConsumerDescriptor();
    }
}
