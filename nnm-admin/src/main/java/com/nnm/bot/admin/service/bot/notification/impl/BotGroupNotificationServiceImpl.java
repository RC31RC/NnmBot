package com.nnm.bot.admin.service.bot.notification.impl;

import com.nnm.bot.admin.config.NotificationJobProperties;
import com.nnm.bot.core.config.ClusterProperties;
import java.time.Duration;
import com.nnm.bot.admin.constant.bot.BotManagementErrorCode;
import com.nnm.bot.admin.constant.bot.notification.BotNotificationConstants.GroupDeliveryStatus;
import com.nnm.bot.admin.pojo.dto.bot.notification.BotGroupNotificationDTO;
import com.nnm.bot.admin.pojo.dto.bot.notification.BotGroupNotificationReportDTO.DeliveryDTO;
import com.nnm.bot.admin.pojo.dto.bot.notification.BotGroupNotificationReportDTO;
import com.nnm.bot.admin.pojo.dto.bot.notification.BotNotificationPreviewDTO;
import com.nnm.bot.admin.pojo.entity.bot.channel.BotChannelInstance;
import com.nnm.bot.admin.repository.bot.channel.BotChannelInstanceRepository;
import com.nnm.bot.admin.service.bot.notification.BotGroupNotificationService;
import com.nnm.bot.common.error.SystemException;
import com.nnm.bot.common.validation.BusinessAssert;
import com.nnm.bot.core.channel.constant.BotChannelCapability;
import com.nnm.bot.core.channel.model.BotChannelKey;
import com.nnm.bot.core.channel.notification.constant.NotificationConstants.GroupResultStatus;
import com.nnm.bot.core.channel.notification.store.GroupNotificationResultStore;
import com.nnm.bot.core.channel.notification.store.NotificationCancellationStore;
import com.nnm.bot.core.channel.notification.store.NotificationResourceStorage;
import com.nnm.bot.core.channel.runtime.ClusterBotRuntime;
import com.nnm.bot.core.config.BotNotificationProperties;
import com.nnm.bot.core.config.ReplyProperties;
import com.nnm.bot.core.group.domain.BotGroup;
import com.nnm.bot.core.group.domain.BotGroupBot;
import com.nnm.bot.core.group.service.BotGroupBindingService;
import com.nnm.bot.core.group.service.BotGroupService;
import com.nnm.bot.core.messaging.model.BotProactiveTarget;
import com.nnm.bot.core.mq.message.notification.GroupNotificationDTO;
import com.nnm.bot.core.mq.message.notification.GroupNotificationMessage;
import com.nnm.bot.core.mq.message.notification.NotificationResourceManifest;
import com.nnm.bot.core.plugin.api.ReplyBlock;
import com.nnm.bot.core.plugin.api.ReplyBlock.Image;
import com.nnm.bot.core.plugin.api.ReplyBlock.Markdown;
import com.nnm.bot.core.plugin.api.ReplyBlock.Text;
import com.nnm.bot.core.plugin.constant.CommandExecutionConstants.CommandErrorCode;
import com.nnm.bot.core.plugin.response.DeliveryReport;
import com.nnm.bot.core.plugin.response.ProactiveReplyDispatcher;
import com.nnm.bot.core.plugin.response.ResponsePlan;
import com.nnm.bot.core.task.service.TaskProgressReporter;
import io.github.rdt.consistency.OutboxStore;
import io.github.rdt.exception.RdtErrorCode;
import io.github.rdt.exception.RdtQueueException;
import io.github.rdt.queue.RdtMessageSendManager;
import io.github.rdt.queue.PublishMode;
import jakarta.annotation.Resource;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

/** 解析群发目标和资源并投递通知，隔离单条投递故障。 */
@Slf4j
@Service
public class BotGroupNotificationServiceImpl implements BotGroupNotificationService {
    @Resource
    private BotGroupService botGroupService;
    @Resource
    private BotGroupBindingService botGroupBindingService;
    @Resource
    private BotChannelInstanceRepository botChannelInstanceRepository;
    @Resource
    private RdtMessageSendManager rdtMessageSendManager;
    /** 只有显式启用 JDBC 中继且队列确认未接收时，才启用持久化补偿。 */
    @Resource
    private ObjectProvider<OutboxStore> outboxStoreProvider;
    /** 单个目标独立提交，等待渠道回执时释放数据库连接。 */
    @Resource
    private PlatformTransactionManager platformTransactionManager;
    @Resource
    private GroupNotificationResultStore groupNotificationResultStore;
    @Resource
    private BotNotificationProperties botNotificationProperties;
    /** 预约任务进入未知状态前的处理时限及单次群发窗口。 */
    @Resource
    private NotificationJobProperties notificationJobProperties;
    /** 发送操作不可超过管理任务的总时限。 */
    @Resource
    private ClusterProperties clusterProperties;
    @Resource
    private ReplyProperties replyProperties;
    @Resource
    private ClusterBotRuntime clusterBotRuntime;
    @Resource
    private ProactiveReplyDispatcher proactiveReplyDispatcher;
    @Resource
    private NotificationResourceStorage notificationResourceStorage;
    @Resource
    private NotificationCancellationStore notificationCancellationStore;

    /**
     * 预览机器人业务群通知。
     *
     * @param ownerId 所有者标识
     * @param botGroupNotification 机器人业务群通知
     * @return 匹配到的机器人通知预览DTO列表
     */
    @Override
    public List<BotNotificationPreviewDTO> preview(long ownerId, BotGroupNotificationDTO botGroupNotification) {
        botGroupNotification.content().validate(replyProperties);
        botGroupNotification.content().resourceIds().forEach(id -> notificationResourceStorage.owned(ownerId, id));
        return targets(
            botGroupNotification, notificationResourceStorage.drafts(ownerId,
                botGroupNotification.content().resourceIds()))
            .stream()
            .map(
                target -> new BotNotificationPreviewDTO(target.group().getId(), target.group().getName(),
                    target.platform(), target
                        .target() == null ? "" : target.target()
                            .botAccountId(),
                    target.conversationId(), !target.plans()
                        .isEmpty(),
                    target.reason(),
                    target.plans().stream()
                        .map(plan -> new BotNotificationPreviewDTO.MessageDTO(plan.logicalMessage(), plan.part(),
                            previewBlocks(target, plan), plan.text(), markdownContent(plan),
                            plan.actions().stream()
                                .map(action -> new BotNotificationPreviewDTO.ActionDTO(action.action().label(),
                                    action.action().value(), action.presentation()))
                                .toList()))
                        .toList()))
            .toList();
    }

    /** 预览按实际投递顺序展示提醒和内容块，图片单独成条时也只提醒一次。 */
    private static List<String> previewBlocks(Target target, ResponsePlan plan) {
        List<String> blocks = new ArrayList<>();
        if (target.target().mentionAll() && plan == target.plans().getFirst()) {
            blocks.add("MENTION_ALL");
        }
        for (ReplyBlock block : plan.blocks()) {
            blocks.add(switch (block) {
                case Text ignored -> "TEXT";
                case Image ignored -> "IMAGE";
                case Markdown ignored -> "MARKDOWN";
                default -> throw new SystemException(CommandErrorCode.DELIVERY_PLAN_INVALID,
                    "Unsupported notification preview block");
            });
        }
        return List.copyOf(blocks);
    }

    /**
     * 发送机器人业务群通知报告。
     *
     * @param botGroupNotificationDTO 业务输入中的机器人业务群通知
     * @param manifest 清单
     * @param reporter 上报器
     * @return 机器人业务群通知报告
     * @throws InterruptedException 等待或执行期间线程被中断
     */
    @Override
    public BotGroupNotificationReportDTO send(BotGroupNotificationDTO botGroupNotificationDTO,
        NotificationResourceManifest manifest, TaskProgressReporter reporter) throws InterruptedException {
        botGroupNotificationDTO.content().validate(replyProperties);
        List<DeliveryDTO> deliveries = new ArrayList<>();
        // 目标先按群及渠道去重。只为本次真正入队的目标启动回执计时，并为最终报告预留时间。
        Duration budget = notificationJobProperties.getStaleTimeout();
        if (clusterProperties.taskTimeout().compareTo(budget) < 0)
            budget = clusterProperties.taskTimeout();
        Instant deadline = Instant.now().plus(budget).minus(budget.dividedBy(20));
        if (manifest.expiresAt().isBefore(deadline))
            deadline = manifest.expiresAt();
        List<Target> destinations = targets(botGroupNotificationDTO, manifest);
        int total = destinations.size();
        int next = 0;
        int window = notificationJobProperties.getMaxInFlightTargets();
        Map<UUID, PendingDelivery> waiting = new LinkedHashMap<>();
        while (next < total || !waiting.isEmpty()) {
            boolean cancelled = next < total && waiting.size() < window
                && notificationCancellationStore.cancelled(manifest.submissionId());
            while (next < total && waiting.size() < window) {
                Target selected = destinations.get(next++);
                DeliveryDTO delivery = new DeliveryDTO(selected.group().getId(), selected.group().getName(),
                    selected.platform(), selected.conversationId(), GroupDeliveryStatus.IN_PROGRESS, "", null);
                if (cancelled) {
                    deliveries.add(outcome(delivery, GroupDeliveryStatus.CANCELLED, "通知已取消，未入队", null));
                    continue;
                }
                if (selected.plans().isEmpty()) {
                    deliveries.add(outcome(delivery, GroupDeliveryStatus.SKIPPED, selected.reason(), null));
                    continue;
                }
                Instant now = Instant.now();
                if (!now.isBefore(deadline)) {
                    deliveries.add(outcome(delivery, GroupDeliveryStatus.FAILED, "任务已超时，未入队", null));
                    continue;
                }
                Instant expires = now.plus(botNotificationProperties.responseTimeout());
                if (expires.isAfter(deadline))
                    expires = deadline;
                UUID id = UUID.nameUUIDFromBytes(
                    (manifest.submissionId() + ":" + selected.target().identity()).getBytes(StandardCharsets.UTF_8));
                GroupNotificationDTO notification = new GroupNotificationDTO(id, selected.target(),
                    botGroupNotificationDTO.content(), manifest, expires);
                GroupNotificationMessage message = new GroupNotificationMessage(notification);
                try {
                    rdtMessageSendManager.sendToInstance(message, selected.owner(), PublishMode.DIRECT);
                } catch (RdtQueueException rejected) {
                    // 仅对确认未写入的容量拒绝补偿。网络超时等结果不明的错误仍向上传递。
                    if (rejected.code() != RdtErrorCode.QUEUE_CAPACITY
                        || outboxStoreProvider.getIfAvailable() == null) {
                        String reason = switch (rejected.code()) {
                            case QUEUE_CAPACITY -> "通知队列已满";
                            case MESSAGE_TOO_LARGE -> "通知内容超过队列载荷限制";
                            default -> "通知入队失败";
                        };
                        deliveries.add(outcome(delivery, GroupDeliveryStatus.FAILED, reason, null));
                        log.warn("Notification enqueue rejected submission={} target={} code={}",
                            botGroupNotificationDTO.submissionId(), id, rejected.code());
                        continue;
                    }
                    TransactionTemplate transactionTemplate = new TransactionTemplate(platformTransactionManager);
                    transactionTemplate.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
                    transactionTemplate.executeWithoutResult(
                        status -> rdtMessageSendManager.sendToInstance(message, selected.owner(), PublishMode.OUTBOX));
                }
                waiting.put(id, new PendingDelivery(delivery, expires));
            }
            if (waiting.isEmpty())
                break;
            // 一次批量收齐可用回执。到期但已入队的目标保留未知状态，不自动重发。
            groupNotificationResultStore.findAll(waiting.keySet())
                .forEach((id, result) -> deliveries.add(outcome(waiting.remove(id).delivery(),
                    deliveryStatus(result.status()), result.message(), result.report())));
            Instant checkedAt = Instant.now();
            waiting.values().removeIf(pending -> {
                if (checkedAt.isBefore(pending.expiresAt()))
                    return false;
                deliveries.add(outcome(pending.delivery(), GroupDeliveryStatus.UNKNOWN, "未取得最终结果，请核实后决定是否重试", null));
                return true;
            });
            reporter.report("SENDING", "等待各目标逐条发送结果", deliveries.size(), total);
            if (!waiting.isEmpty() && (next == total || waiting.size() == window))
                Thread.sleep(botNotificationProperties.pollInterval());
        }
        int succeeded = (int)deliveries.stream().filter(item -> item.status() == GroupDeliveryStatus.SUCCEEDED).count();
        int skipped = (int)deliveries.stream()
            .filter(
                item -> item.status() == GroupDeliveryStatus.SKIPPED || item.status() == GroupDeliveryStatus.CANCELLED)
            .count();
        reporter.report("COMPLETED", "通知任务结束", total, total);
        return new BotGroupNotificationReportDTO(succeeded, deliveries.size() - succeeded - skipped, skipped,
            List.copyOf(deliveries));
    }

    /**
     * 返回符合当前条件的目标集合。
     *
     * @param botGroupNotificationDTO 业务输入中的机器人业务群通知
     * @param manifest 清单
     * @return 匹配到的目标列表
     */
    private List<Target> targets(BotGroupNotificationDTO botGroupNotificationDTO,
        NotificationResourceManifest manifest) {
        List<Long> ids = botGroupNotificationDTO.groupIds().stream().distinct().toList();
        BusinessAssert.isTrue(!ids.isEmpty() && ids.size() <= 200, BotManagementErrorCode.GROUP_SELECTION_INVALID);
        Map<Long, BotGroup> selected =
            botGroupService.findGroups(ids).stream().collect(Collectors.toMap(BotGroup::getId, Function.identity()));
        BusinessAssert.isTrue(selected.size() == ids.size(), BotManagementErrorCode.GROUP_SELECTION_MISSING);
        List<BotGroupBot> candidates = botGroupBindingService.enabledBindings(ids).stream()
            .sorted(Comparator.comparingInt(BotGroupBot::getReplyPriority).thenComparing(BotGroupBot::getId)).toList();
        Map<Long,
            BotChannelInstance> bots = botChannelInstanceRepository
                .findAllById(candidates.stream().map(BotGroupBot::getBotInstanceId).distinct().toList()).stream()
                .collect(Collectors.toMap(BotChannelInstance::getId, Function.identity()));
        Map<BotChannelKey, String> connectedOwners = clusterBotRuntime.connectedOwners(bots.values().stream()
            .map(bot -> new BotChannelKey(bot.getPlatform(), bot.getBotAccountId())).distinct().toList());
        Map<String, Target> destinations = new LinkedHashMap<>();
        HashSet<Long> represented = new HashSet<Long>();
        boolean mentionAll = botGroupNotificationDTO.mentionAll();
        for (BotGroupBot binding : candidates) {
            BotGroup group = selected.get(binding.getGroupId());
            BotChannelInstance bot = bots.get(binding.getBotInstanceId());
            if (group == null || !group.isEnabled() || bot == null || !bot.isEnabled())
                continue;
            // 在选路前按协议能力过滤。双渠道群不会额外收到一份无提醒的普通消息。
            if (mentionAll && !bot.getPlatform().capabilities().contains(BotChannelCapability.GROUP_MENTION_ALL))
                continue;
            // 绑定完成但尚未激活的群没有可发送的会话标识，继续检查同群的其他绑定。
            String scopeKey = binding.getScopeKey();
            if (scopeKey == null || scopeKey.isBlank())
                continue;
            BotProactiveTarget botProactiveTarget =
                new BotProactiveTarget(bot.getPlatform(), bot.getBotAccountId(), scopeKey, List.of(), mentionAll);
            represented.add(group.getId());
            Target existing = destinations.get(botProactiveTarget.identity());
            if (existing != null && !existing.plans().isEmpty())
                continue;
            String owner = connectedOwners.get(new BotChannelKey(bot.getPlatform(), bot.getBotAccountId()));
            List<ResponsePlan> plans = owner != null
                ? proactiveReplyDispatcher.preview(botProactiveTarget, botGroupNotificationDTO.content(), manifest)
                : List.of();
            destinations.put(botProactiveTarget.identity(), new Target(group, bot.getPlatform().name(), scopeKey,
                botProactiveTarget, owner, plans, plans.isEmpty() ? "没有在线且满足完整展示方案的机器人" : ""));
        }
        List<Target> result = new ArrayList<>(destinations.values());
        for (Long id : ids) {
            BotGroup group = selected.get(id);
            if (!represented.contains(id)) {
                String reason = mentionAll ? "没有支持 @全体成员 的可用群组绑定" : "没有可用群组绑定";
                result.add(new Target(group, "", "", null, null, List.of(), group.isEnabled() ? reason : "群组已停用"));
            }
        }
        return List.copyOf(result);
    }

    /**
     * 提供处理结果。
     *
     * @param target 当前操作使用的投递
     * @param status 状态
     * @param message 消息
     * @param report 报告
     * @return 处理结果
     */
    private DeliveryDTO outcome(DeliveryDTO target, GroupDeliveryStatus status, String message, DeliveryReport report) {
        return new DeliveryDTO(target.groupId(), target.groupName(), target.platform(), target.conversationId(), status,
            message, report);
    }

    /** 保留同一平台消息中所有 Markdown 块，供管理端预览表格和完整正文。 */
    private static String markdownContent(ResponsePlan plan) {
        String markdown = plan.blocks().stream().filter(Markdown.class::isInstance).map(Markdown.class::cast)
            .map(block -> block.message().content()).filter(Objects::nonNull).collect(Collectors.joining("\n\n"));
        return markdown.isBlank() ? null : markdown;
    }

    /** @param status 消费端结果；@return 管理端逐群投递状态。 */
    private static GroupDeliveryStatus deliveryStatus(GroupResultStatus status) {
        return switch (status) {
            case IN_PROGRESS -> GroupDeliveryStatus.IN_PROGRESS;
            case CANCELLED -> GroupDeliveryStatus.CANCELLED;
            case SUCCEEDED -> GroupDeliveryStatus.SUCCEEDED;
            case PARTIAL -> GroupDeliveryStatus.PARTIAL;
            case FAILED -> GroupDeliveryStatus.FAILED;
            case UNKNOWN -> GroupDeliveryStatus.UNKNOWN;
        };
    }

    /** 等待单个目标的回执，仅在本次群发期间持有。 */
    private record PendingDelivery(DeliveryDTO delivery, Instant expiresAt) {
    }

    /** 去重后允许发送的目标或跳过原因。 */
    private record Target(BotGroup group, String platform, String conversationId, BotProactiveTarget target,
        String owner, List<ResponsePlan> plans, String reason) {
    }
}
