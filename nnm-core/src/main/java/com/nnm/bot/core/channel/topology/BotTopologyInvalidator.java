package com.nnm.bot.core.channel.topology;

import com.nnm.bot.core.mq.message.topology.BotTopologyRefreshMessage;
import com.nnm.bot.core.plugin.response.CommandTemplateCache;
import io.github.rdt.queue.RdtMessageSendManager;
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
    /** 模板变动提交后只重读本次修改的主题。 */
    @Resource
    private CommandTemplateCache commandTemplateCache;
    /** 提供本节点可原子替换的拓扑快照。 */
    @Resource
    private BotTopologyStore botTopologyStore;
    /** 通过可靠消息队列广播拓扑版本或变更的模板主题 ID。 */
    @Resource
    private RdtMessageSendManager rdtMessageSendManager;

    /** 群组或渠道的变动沿用拓扑快照广播。 */
    public void invalidateAfterCommit() {
        afterCommit(() -> {
            String version;
            try {
                botTopologyStore.refresh();
                version = botTopologyStore.snapshot().version();
            } catch (RuntimeException failure) {
                log.error("配置已提交，本节点拓扑刷新失败，等待周期校验", failure);
                version = "invalidate:" + UUID.randomUUID();
            }
            broadcast(new BotTopologyRefreshMessage(version));
        });
    }

    /** 模板写入提交后只刷新所属主题。即使本地查询失败，也需要通知其他节点。 */
    public void invalidateTemplatesAfterCommit(long themeId) {
        afterCommit(() -> {
            try {
                commandTemplateCache.refreshTheme(themeId);
            } catch (RuntimeException failure) {
                log.error("模板已提交，本节点等待定时补偿 themeId={}", themeId, failure);
            }
            broadcast(BotTopologyRefreshMessage.forTemplateTheme(themeId));
        });
    }

    /** 广播失败不改变已提交的业务结果，其他节点由定时任务补偿。 */
    private void broadcast(BotTopologyRefreshMessage message) {
        try {
            rdtMessageSendManager.send(message);
        } catch (RuntimeException failure) {
            log.error("配置变更广播失败，等待各节点周期校验", failure);
        }
    }

    /** 回滚时不发布失效消息，无事务时立即执行。 */
    private void afterCommit(Runnable refresh) {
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
