package com.nnm.bot.core.channel.topology;

import com.nnm.bot.core.mq.message.topology.BotTopologyRefreshMessage;
import io.github.rdt.queue.RdtMessageSendManager;
import com.nnm.bot.core.plugin.response.CommandTemplateCache;
import jakarta.annotation.Resource;
import java.util.UUID;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/** 在配置事务提交后刷新本节点拓扑并通知集群其他节点。 */
@Slf4j
@Component
public class BotTopologyInvalidator {
    /** 仅在模板发生变动时重载全部正文。 */
    @Resource
    private CommandTemplateCache commandTemplateCache;
    /** 提供本节点可原子替换的拓扑快照。 */
    @Resource
    private BotTopologyStore botTopologyStore;
    /** 通过可靠消息队列广播拓扑版本。 */
    @Resource
    private RdtMessageSendManager rdtMessageSendManager;

    /** 注册提交后失效动作；无事务时立即执行。 */
    public void invalidateAfterCommit() {
        invalidateAfterCommit(true);
    }

    /** 纯模板修改复用集群广播，使用独立标识，避免每次保存都重读渠道。 */
    public void invalidateTemplatesAfterCommit() {
        invalidateAfterCommit(false);
    }

    /** 群组切换主题时同时重读拓扑；回滚事务不会触发失效。 */
    private void invalidateAfterCommit(boolean reloadTopology) {
        Runnable refresh = () -> {
            if (!reloadTopology) {
                try {
                    commandTemplateCache.refresh();
                } catch (RuntimeException failure) {
                    log.error("模板已提交，本节点将继续使用上次成功快照", failure);
                }
            }
            String version = "invalidate:" + UUID.randomUUID();
            try {
                if (reloadTopology) {
                    botTopologyStore.refresh();
                }
                version = reloadTopology ? botTopologyStore.snapshot().version() : BotTopologyRefreshMessage.TEMPLATES;
            } catch (RuntimeException failure) {
                // 数据已提交，刷新故障不能把成功写入伪装成失败；仍通知其他节点并由周期校验补偿。
                log.error("配置已提交，本节点拓扑刷新失败，等待周期校验", failure);
            }
            try {
                rdtMessageSendManager.send(new BotTopologyRefreshMessage(version));
            } catch (RuntimeException failure) {
                log.error("配置已提交，拓扑版本广播失败，等待各节点周期校验", failure);
            }
        };
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                /** 在当前数据库事务提交成功后执行已登记的操作。 */
                @Override
                public void afterCommit() {
                    refresh.run();
                }
            });
        } else {
            refresh.run();
        }
    }
}
