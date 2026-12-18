package com.nnm.bot.core.channel.runtime;

import com.nnm.bot.core.channel.model.BotChannelInstanceRecord;
import com.nnm.bot.core.channel.model.BotScopeDiscoveryResult;
import com.nnm.bot.core.channel.model.BotMemberQueryResult;
import com.nnm.bot.core.channel.registry.ChannelProviderRegistry;
import com.nnm.bot.core.channel.constant.BotChannelCapability;
import jakarta.annotation.Resource;
import java.util.List;
import org.springframework.stereotype.Component;

/** 按渠道能力合同路由作用域发现请求。 */
@Component
public class BotScopeDiscoveryRouter {

    @Resource
    private ChannelProviderRegistry channelProviderRegistry;

    /**
     * 返回发现。
     *
     * @param instance 实例
     * @return 机器人作用域发现结果
     */
    public BotScopeDiscoveryResult discover(BotChannelInstanceRecord instance) {
        if (!instance.platform().capabilities().contains(BotChannelCapability.GROUP_DISCOVERY)) {
            return BotScopeDiscoveryResult.unsupported("渠道未提供群组发现能力");
        }
        return channelProviderRegistry.scopeDiscovery(instance.platform()).map(provider -> provider.discover(instance))
            .orElseGet(() -> BotScopeDiscoveryResult.unsupported("渠道未注册群组发现服务"));
    }

    /**
     * 返回查询成员集合。
     *
     * @param instance 实例
     * @param scopeKey 作用域键
     * @return 机器人成员查询结果
     */
    public BotMemberQueryResult queryMembers(BotChannelInstanceRecord instance, String scopeKey) {
        return channelProviderRegistry.groupMemberQuery(instance.platform())
            .map(provider -> provider.query(instance, scopeKey))
            .orElseGet(() -> new BotMemberQueryResult(List.of(), false));
    }
}
