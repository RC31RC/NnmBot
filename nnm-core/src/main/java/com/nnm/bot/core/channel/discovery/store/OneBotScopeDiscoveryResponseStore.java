package com.nnm.bot.core.channel.discovery.store;

import com.nnm.bot.core.channel.model.BotScopeDiscoveryResult;
import com.nnm.bot.core.config.ClusterProperties;
import io.github.rdt.state.SharedStateStore;
import jakarta.annotation.Resource;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;

/** 跨实例发现响应属于共享运行状态，不能作为本地查询缓存处理。 */
@Service
public class OneBotScopeDiscoveryResponseStore {
    @Resource
    private SharedStateStore sharedStateStore;
    @Resource
    private ClusterProperties clusterProperties;

    /**
     * 返回结果键。
     *
     * @param requestId 请求标识
     * @return 对应的结果键
     */
    public static String resultKey(UUID requestId) {
        return "onebot-scope-discovery-result:" + requestId;
    }

    /**
     * 保存OneBot作用域发现响应存储。
     *
     * @param requestId 请求标识
     * @param botScopeDiscoveryResult 机器人作用域发现结果
     */
    public void save(UUID requestId, BotScopeDiscoveryResult botScopeDiscoveryResult) {
        sharedStateStore.put(resultKey(requestId), botScopeDiscoveryResult, clusterProperties.discoveryTimeout());
    }

    /**
     * 查找OneBot作用域发现响应存储。
     *
     * @param requestId 请求标识
     * @return 匹配到的结果，找不到时为空
     */
    public Optional<BotScopeDiscoveryResult> find(UUID requestId) {
        return sharedStateStore.get(resultKey(requestId), BotScopeDiscoveryResult.class);
    }
}
