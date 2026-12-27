package com.nnm.bot.core.plugin.response;

import com.nnm.bot.core.plugin.response.DeliveryReport.Item;
import com.nnm.bot.core.mq.message.notification.NotificationContent;
import com.nnm.bot.core.mq.message.notification.NotificationResourceManifest;
import com.nnm.bot.core.channel.notification.store.NotificationResourceStorage;
import com.nnm.bot.core.channel.notification.store.NotificationCancellationStore;
import com.nnm.bot.core.channel.model.BotChannelKey;
import com.nnm.bot.core.messaging.constant.BotMessageScope;
import com.nnm.bot.core.channel.runtime.ClusterBotRuntime;
import com.nnm.bot.core.messaging.exception.BotMessageNotSentException;
import com.nnm.bot.core.messaging.model.BotProactiveTarget;
import com.nnm.bot.core.messaging.model.PreparedBotMessage;
import com.nnm.bot.core.messaging.sender.BotProactiveMessageSenderRouter;
import com.nnm.bot.core.messaging.exception.BotMessageDiagnostics;
import com.nnm.bot.core.plugin.api.CommandAttachment;
import com.nnm.bot.core.plugin.constant.CommandDeliveryConstants.DeliveryStatus;
import com.nnm.bot.core.plugin.response.receipt.DeliveryReceiptContextDTO;
import com.nnm.bot.core.plugin.response.receipt.DeliveryReceiptService;
import jakarta.annotation.Resource;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

/** 与命令共用内容、规划和报告；主动发送不执行插件、不扣费、不借被动回执。 */
@Slf4j
@Component
public class ProactiveReplyDispatcher {
    @Resource
    private ReplyPlanner replyPlanner;
    @Resource
    private BotProactiveMessageSenderRouter botProactiveMessageSenderRouter;
    /** 为已编排的通知准备并发送平台消息。 */
    @Resource
    private ReplyDeliveryExecutor replyDeliveryExecutor;
    /** 与命令回复共用报告生成与未知回执处理。 */
    @Resource
    private DeliveryReceiptService deliveryReceiptService;
    @Resource
    private NotificationResourceStorage notificationResourceStorage;
    @Resource
    private ClusterBotRuntime clusterBotRuntime;
    @Resource
    private NotificationCancellationStore notificationCancellationStore;
    @Resource
    private NotificationDeliveryGuard notificationDeliveryGuard;

    /**
     * 为主动发送请求生成回复计划预览。
     *
     * @param botProactiveTarget 机器人主动目标
     * @param content 内容
     * @param manifest 清单
     * @return 匹配到的响应方案列表
     */
    public List<ResponsePlan> preview(BotProactiveTarget botProactiveTarget, NotificationContent content,
        NotificationResourceManifest manifest) {
        ReplyTarget capabilities = botProactiveMessageSenderRouter.target(botProactiveTarget);
        Map<UUID, CommandAttachment> attachments = new LinkedHashMap<>();
        RuntimeException failure = null;
        try {
            for (UUID id : content.resourceIds())
                attachments.put(id, notificationResourceStorage.materialize(manifest, id));
            return replyPlanner
                .plan(capabilities,
                    content.presentation().resolve(botProactiveTarget.platform(), BotMessageScope.GROUP),
                    content.replies(attachments::get))
                .map(plans -> replyPlanner.compile(capabilities, plans)).orElse(List.of());
        } catch (RuntimeException exception) {
            failure = exception;
            throw exception;
        } finally {
            RuntimeException cleanup = null;
            for (CommandAttachment attachment : attachments.values()) {
                try {
                    attachment.close();
                } catch (RuntimeException exception) {
                    if (cleanup == null)
                        cleanup = exception;
                    else
                        cleanup.addSuppressed(exception);
                }
            }
            if (cleanup != null) {
                if (failure != null)
                    failure.addSuppressed(cleanup);
                else
                    throw cleanup;
            }
        }
    }

    /**
     * 派发投递结果。
     *
     * @param target 当前操作使用的机器人主动目标
     * @param content 内容
     * @param manifest 清单
     * @param expiresAt 本次操作使用的截止时间
     * @return 投递结果
     */
    public DeliveryReport dispatch(BotProactiveTarget target, NotificationContent content,
        NotificationResourceManifest manifest, Instant expiresAt) {
        List<ResponsePlan> plans = List.of();
        List<PreparedBotMessage> prepared = new ArrayList<>();
        Map<UUID, CommandAttachment> attachments = new LinkedHashMap<>();
        List<Item> items = new ArrayList<>();
        List<String> cleanupFailures = new ArrayList<>();
        RuntimeException failure = null;
        int attempted = -1;
        try {
            for (UUID id : content.resourceIds())
                attachments.put(id, notificationResourceStorage.materialize(manifest, id));
            ReplyTarget capabilities = botProactiveMessageSenderRouter.target(target);
            plans = replyPlanner
                .plan(capabilities, content.presentation().resolve(target.platform(), BotMessageScope.GROUP),
                    content.replies(attachments::get))
                .map(selected -> replyPlanner.compile(capabilities, selected))
                .orElseThrow(() -> new BotMessageNotSentException("目标能力已变化，通知无法完整发送"));
            // 通知可拆分为多条平台消息。只在第一条附加全体提醒，权限复核始终使用原始任务目标。
            BotProactiveTarget partTarget = target;
            for (ResponsePlan plan : plans) {
                validate(target, expiresAt, manifest.submissionId());
                prepared.add(replyDeliveryExecutor.prepare(partTarget, plan));
                if (partTarget.mentionAll()) {
                    partTarget = new BotProactiveTarget(target.platform(), target.botAccountId(),
                        target.conversationId(), List.of(), false);
                }
            }
            for (int index = 0; index < prepared.size(); index++) {
                validate(target, expiresAt, manifest.submissionId());
                attempted = index;
                items.add(replyDeliveryExecutor.send(prepared.get(index), plans.get(index), target.botAccountId()));
                attempted = -1;
            }
        } catch (RuntimeException exception) {
            failure = exception;
            if (plans.isEmpty()) {
                for (int index = 0; index < content.messages().size(); index++) {
                    items.add(new DeliveryReport.Item(index, 0, target.botAccountId(), null, DeliveryStatus.NOT_SENT,
                        exception.getMessage()));
                }
            } else {
                for (int index = items.size(); index < plans.size(); index++) {
                    DeliveryStatus status = deliveryReceiptService.failureStatus(index == attempted, exception);
                    ResponsePlan plan = plans.get(index);
                    items.add(new DeliveryReport.Item(plan.logicalMessage(), plan.part(), target.botAccountId(), null,
                        status, exception.getMessage()));
                }
            }
        } finally {
            prepared.forEach(message -> cleanup(message, cleanupFailures));
            attachments.values().forEach(attachment -> cleanup(attachment, cleanupFailures));
        }
        DeliveryReceiptContextDTO receiptContext = new DeliveryReceiptContextDTO(target.platform(),
            target.conversationId(), manifest.submissionId().toString(), null);
        DeliveryReport report = deliveryReceiptService.finish(receiptContext, items, plans, cleanupFailures, failure);
        if (failure != null) {
            log.warn("主动消息投递失败 submissionId={} 渠道={} 原因={}", manifest.submissionId(), target.platform(),
                BotMessageDiagnostics.reason(failure));
            throw new ReplyDeliveryException(report, failure);
        }
        return report;
    }

    /**
     * 校验主动回复分发器。
     *
     * @param target 当前操作使用的机器人主动目标
     * @param expiresAt 本次操作使用的截止时间
     * @param submissionId 提交标识
     */
    private void validate(BotProactiveTarget target, Instant expiresAt, UUID submissionId) {
        if (notificationCancellationStore.cancelled(submissionId))
            throw new BotMessageNotSentException("通知已取消，未提交部分停止发送");
        notificationDeliveryGuard.validate(submissionId, target);
        if (!Instant.now().isBefore(expiresAt)
            || !clusterBotRuntime.isLocalOwner(new BotChannelKey(target.platform(), target.botAccountId()))) {
            throw new BotMessageNotSentException("通知已过期或当前节点不再持有目标连接");
        }
    }

    /**
     * 关闭清理。
     *
     * @param autoCloseable {@code autoCloseable}
     * @param failures 失败记录
     */
    private void cleanup(AutoCloseable autoCloseable, List<String> failures) {
        try {
            autoCloseable.close();
        } catch (Exception exception) {
            failures.add(exception.toString());
            log.error("Notification resource cleanup failed; accepted/unknown outcomes remain unchanged", exception);
        }
    }
}
