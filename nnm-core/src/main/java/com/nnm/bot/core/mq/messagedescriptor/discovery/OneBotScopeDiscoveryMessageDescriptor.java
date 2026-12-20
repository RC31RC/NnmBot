package com.nnm.bot.core.mq.messagedescriptor.discovery;

import com.nnm.bot.core.mq.consumerdescriptor.discovery.OneBotScopeDiscoveryConsumerDescriptor;
import com.nnm.bot.core.mq.message.discovery.OneBotScopeDiscoveryDTO;
import io.github.rdt.queue.ConsumerDescriptor;
import io.github.rdt.queue.MessageDescriptor;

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

    /** 仅持有机器人连接的节点接收该请求。 */
    @Override
    public boolean instanceScoped() {
        return true;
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
