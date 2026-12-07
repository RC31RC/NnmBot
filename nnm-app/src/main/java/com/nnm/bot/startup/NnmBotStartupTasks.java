package com.nnm.bot.startup;

import com.nnm.bot.core.channel.runtime.ClusterBotRuntime;
import com.nnm.bot.core.channel.topology.BotTopologyStore;
import jakarta.annotation.Resource;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.core.task.AsyncTaskExecutor;
import org.springframework.stereotype.Component;

/** 在应用就绪后为本节点加载拓扑并按连接归属完成接管。 */
@Component
public class NnmBotStartupTasks {
    private static final Logger LOGGER = LoggerFactory.getLogger(NnmBotStartupTasks.class);

    /** 将节点初始化交给有界 I/O 执行器。 */
    @Resource(name = "applicationTaskExecutor")
    private AsyncTaskExecutor startupTaskExecutor;
    /** 为首次连接归属判断提供本节点的拓扑快照。 */
    @Resource
    private BotTopologyStore botTopologyStore;
    /** 认领当前节点应持有的机器人连接。 */
    @Resource
    private ClusterBotRuntime clusterBotRuntime;

    /** 先发布拓扑快照，再使用同一快照对齐本节点的连接。 */
    @EventListener(ApplicationReadyEvent.class)
    public void initializeBotConnections() {
        startupTaskExecutor.execute(() -> {
            try {
                botTopologyStore.refresh();
                clusterBotRuntime.reconcile();
            } catch (RuntimeException exception) {
                LOGGER.warn("应用启动时加载机器人拓扑或接管连接失败", exception);
            }
        });
    }
}
