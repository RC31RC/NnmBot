package com.nnm.bot.core.plugin.registry;

import com.nnm.bot.core.mq.message.command.CommandRegistryRefreshMessage;
import io.github.rdt.queue.RdtMessageSendManager;
import jakarta.annotation.Resource;
import java.util.UUID;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

/** 在管理端配置提交后通知所有实例重读命令配置。 */
@Slf4j
@Component
public class CommandRegistryInvalidator {
    @Resource
    private RdtMessageSendManager rdtMessageSendManager;

    /** 在当前配置写事务注册 RDT 提交后发布；回滚时旧快照继续有效。 */
    public void invalidateAfterCommit() {
        try {
            // 发送节点也消费广播，各节点由消费线程独立读取快照。
            rdtMessageSendManager.sendAfterCommit(new CommandRegistryRefreshMessage(UUID.randomUUID()));
        } catch (RuntimeException failure) {
            log.error("命令配置刷新广播注册失败，由各节点周期刷新补偿", failure);
        }
    }
}
