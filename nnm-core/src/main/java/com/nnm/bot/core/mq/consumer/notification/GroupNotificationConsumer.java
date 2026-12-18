package com.nnm.bot.core.mq.consumer.notification;

import com.nnm.bot.core.channel.notification.constant.NotificationConstants.LockPurpose;
import com.nnm.bot.core.channel.notification.constant.NotificationConstants.GroupResultStatus;

import com.nnm.bot.core.mq.message.notification.GroupNotificationDTO;
import com.nnm.bot.core.messaging.model.BotProactiveTarget;
import io.github.rdt.lock.LockKey;
import io.github.rdt.lock.RdtLock;
import com.nnm.bot.core.mq.message.notification.GroupNotificationMessage;
import com.nnm.bot.core.channel.notification.GroupNotificationResult;
import com.nnm.bot.core.channel.notification.store.GroupNotificationResultStore;
import com.nnm.bot.core.channel.notification.store.NotificationCancellationStore;
import com.nnm.bot.core.channel.model.BotChannelKey;
import com.nnm.bot.core.channel.runtime.ClusterBotRuntime;
import com.nnm.bot.core.plugin.response.ProactiveReplyDispatcher;
import com.nnm.bot.core.plugin.response.ReplyDeliveryException;
import com.nnm.bot.core.plugin.response.DeliveryReport;
import io.github.rdt.lock.DistributedLockManager;
import com.nnm.bot.core.mq.messagedescriptor.notification.GroupNotificationMessageDescriptor;
import com.nnm.bot.core.mq.consumerdescriptor.notification.GroupNotificationConsumerDescriptor;
import io.github.rdt.queue.RdtMessageConsumer;
import io.github.rdt.spring.annotation.RdtQueueListener;
import jakarta.annotation.Resource;
import java.time.Instant;
import lombok.extern.slf4j.Slf4j;

/** 消费群通知任务并维护结果、额度与逐接收方投递状态。 */
@Slf4j
@RdtQueueListener(topic = GroupNotificationMessageDescriptor.TOPIC, group = GroupNotificationConsumerDescriptor.GROUP)
public class GroupNotificationConsumer implements RdtMessageConsumer<GroupNotificationMessage> {
    @Resource
    private ClusterBotRuntime clusterBotRuntime;
    @Resource
    private ProactiveReplyDispatcher proactiveReplyDispatcher;
    @Resource
    private GroupNotificationResultStore groupNotificationResultStore;
    @Resource
    private DistributedLockManager distributedLockManager;
    @Resource
    private NotificationCancellationStore notificationCancellationStore;

    /**
     * 接收组通知事件并交给对应的业务处理。
     *
     * @param message 消息
     */
    @Override
    @RdtLock
    public void consume(GroupNotificationMessage message) {
        GroupNotificationDTO groupNotification = message.payload();
        if (groupNotification == null || groupNotification.requestId() == null || groupNotification.expiresAt() == null
            || !Instant.now().isBefore(groupNotification.expiresAt()))
            return;
        BotProactiveTarget botProactiveTarget = groupNotification.target();
        BotChannelKey key = new BotChannelKey(botProactiveTarget.platform(), botProactiveTarget.botAccountId());
        if (!clusterBotRuntime.isLocalOwner(key))
            return;
        distributedLockManager.lock(LockKey.forOperation(GroupNotificationConsumer.class, LockPurpose.REQUEST.key(),
            groupNotification.requestId()));
        if (groupNotificationResultStore.find(groupNotification.requestId()).isPresent()
            || !clusterBotRuntime.isLocalOwner(key) || !Instant.now().isBefore(groupNotification.expiresAt()))
            return;
        if (notificationCancellationStore.cancelled(groupNotification.resources().submissionId())) {
            groupNotificationResultStore.save(groupNotification.requestId(),
                new GroupNotificationResult(GroupResultStatus.CANCELLED, "通知已取消，尚未发送", null));
            return;
        }
        groupNotificationResultStore.save(groupNotification.requestId(),
            new GroupNotificationResult(GroupResultStatus.IN_PROGRESS, "通知正在发送", null));
        try {
            DeliveryReport report = proactiveReplyDispatcher.dispatch(botProactiveTarget, groupNotification.content(),
                groupNotification.resources(), groupNotification.expiresAt());
            groupNotificationResultStore.save(groupNotification.requestId(), outcome(report));
        } catch (RuntimeException error) {
            GroupNotificationResult groupNotificationResult =
                error instanceof ReplyDeliveryException delivery ? outcome(delivery.report())
                    : new GroupNotificationResult(GroupResultStatus.UNKNOWN, "渠道发送结果未知，请核实后再决定是否重试", null);
            try {
                groupNotificationResultStore.save(groupNotification.requestId(), groupNotificationResult);
            } catch (RuntimeException persistenceFailure) {
                error.addSuppressed(persistenceFailure);
            }
            log.error("Group notification outcome unknown request={} platform={} account={} conversation={}",
                groupNotification.requestId(), botProactiveTarget.platform(), botProactiveTarget.botAccountId(),
                botProactiveTarget.conversationId(), error);
            throw error;
        }
        log.info("Group notification sent request={} platform={} account={} conversation={}",
            groupNotification.requestId(), botProactiveTarget.platform(), botProactiveTarget.botAccountId(),
            botProactiveTarget.conversationId());
    }

    /**
     * 提供处理结果。
     *
     * @param report 报告
     * @return 处理结果
     */
    private GroupNotificationResult outcome(DeliveryReport report) {
        return switch (report.outcome()) {
            case COMPLETE -> new GroupNotificationResult(GroupResultStatus.SUCCEEDED, "全部平台消息已接受", report);
            case PARTIAL -> new GroupNotificationResult(GroupResultStatus.PARTIAL, "部分消息已接受，后续消息停止发送", report);
            case UNKNOWN -> new GroupNotificationResult(GroupResultStatus.UNKNOWN, "部分消息结果未知，不自动重发", report);
            case FAILED, SILENT -> new GroupNotificationResult(GroupResultStatus.FAILED, "通知未发送，请查看逐条结果", report);
        };
    }
}
