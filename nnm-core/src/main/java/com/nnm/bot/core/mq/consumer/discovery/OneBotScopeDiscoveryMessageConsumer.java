package com.nnm.bot.core.mq.consumer.discovery;

import com.nnm.bot.core.mq.message.discovery.OneBotScopeDiscoveryMessage;

import com.nnm.bot.core.mq.message.discovery.OneBotScopeDiscoveryDTO;
import com.nnm.bot.core.channel.discovery.store.OneBotScopeDiscoveryResponseStore;
import com.nnm.bot.core.channel.model.BotChannelKey;
import com.nnm.bot.core.channel.model.BotScopeDiscoveryResult;
import com.nnm.bot.core.channel.runtime.ClusterBotRuntime;
import com.nnm.bot.core.channel.port.BotLocalScopeDiscoveryProvider;
import com.nnm.bot.core.channel.constant.BotPlatform;
import com.nnm.bot.core.mq.messagedescriptor.discovery.OneBotScopeDiscoveryMessageDescriptor;
import com.nnm.bot.core.mq.consumerdescriptor.discovery.OneBotScopeDiscoveryConsumerDescriptor;
import io.github.rdt.queue.RdtMessageConsumer;
import io.github.rdt.spring.annotation.RdtQueueListener;
import jakarta.annotation.Resource;
import java.time.Instant;
import java.util.List;

/** 消费 OneBot 群组发现请求，只在当前实例持有目标机器人连接时执行本地查询。 */
@RdtQueueListener(topic = OneBotScopeDiscoveryMessageDescriptor.TOPIC,
    group = OneBotScopeDiscoveryConsumerDescriptor.GROUP)
public class OneBotScopeDiscoveryMessageConsumer implements RdtMessageConsumer<OneBotScopeDiscoveryMessage> {
    @Resource
    private ClusterBotRuntime clusterBotRuntime;
    @Resource
    private List<BotLocalScopeDiscoveryProvider> botLocalScopeDiscoveryProviders;
    @Resource
    private OneBotScopeDiscoveryResponseStore oneBotScopeDiscoveryResponseStore;

    /**
     * 接收OneBot作用域发现事件并交给对应的业务处理。
     *
     * @param message 消息
     */
    @Override
    public void consume(OneBotScopeDiscoveryMessage message) {
        OneBotScopeDiscoveryDTO oneBotScopeDiscovery = message.payload();
        if (oneBotScopeDiscovery == null || oneBotScopeDiscovery.expiresAt() == null
            || Instant.now().isAfter(oneBotScopeDiscovery.expiresAt())) {
            return;
        }
        BotPlatform platform =
            oneBotScopeDiscovery.platform() == null ? BotPlatform.ONEBOT : oneBotScopeDiscovery.platform();
        BotChannelKey key = new BotChannelKey(platform, oneBotScopeDiscovery.accountId());
        if (!clusterBotRuntime.isLocalOwner(key)) {
            return;
        }
        BotLocalScopeDiscoveryProvider botLocalScopeDiscoveryProvider = botLocalScopeDiscoveryProviders.stream()
            .filter(item -> item.platform() == platform).findFirst().orElse(null);
        if (botLocalScopeDiscoveryProvider == null)
            return;
        BotScopeDiscoveryResult botScopeDiscoveryResult =
            botLocalScopeDiscoveryProvider.discoverLocal(oneBotScopeDiscovery.accountId());
        oneBotScopeDiscoveryResponseStore.save(oneBotScopeDiscovery.requestId(), botScopeDiscoveryResult);
    }
}
