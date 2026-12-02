package com.nnm.bot.admin.service.bot.notification.impl;

import com.nnm.bot.admin.constant.bot.BotManagementErrorCode;
import com.nnm.bot.admin.constant.bot.notification.BotNotificationConstants.GroupDeliveryStatus;
import com.nnm.bot.core.channel.model.BotChannelSnapshot;
import com.nnm.bot.core.plugin.api.ReplyBlock.Image;
import com.nnm.bot.core.plugin.api.ReplyBlock.Markdown;
import com.nnm.bot.core.plugin.api.ReplyBlock.Text;
import com.nnm.bot.admin.pojo.entity.bot.channel.BotChannelInstance;
import com.nnm.bot.admin.pojo.dto.bot.notification.BotGroupNotificationDTO;
import com.nnm.bot.admin.pojo.dto.bot.notification.BotGroupNotificationReportDTO;
import com.nnm.bot.admin.pojo.dto.bot.notification.BotGroupNotificationReportDTO.DeliveryDTO;
import com.nnm.bot.admin.pojo.dto.bot.notification.BotNotificationPreviewDTO;
import com.nnm.bot.admin.repository.bot.channel.BotChannelInstanceRepository;
import com.nnm.bot.admin.service.bot.notification.BotGroupNotificationService;
import com.nnm.bot.common.error.SystemException;
import com.nnm.bot.core.plugin.constant.CommandExecutionConstants.CommandErrorCode;
import com.nnm.bot.core.task.service.TaskProgressReporter;
import com.nnm.bot.common.validation.BusinessAssert;
import com.nnm.bot.core.mq.message.notification.GroupNotificationMessage;
import com.nnm.bot.core.mq.message.notification.GroupNotificationDTO;
import com.nnm.bot.core.mq.message.notification.NotificationResourceManifest;
import com.nnm.bot.core.channel.notification.constant.NotificationConstants.GroupResultStatus;
import com.nnm.bot.core.channel.notification.store.GroupNotificationResultStore;
import com.nnm.bot.core.channel.notification.store.NotificationCancellationStore;
import com.nnm.bot.core.channel.notification.store.NotificationResourceStorage;
import com.nnm.bot.core.channel.model.BotChannelKey;
import com.nnm.bot.core.channel.runtime.ClusterBotRuntime;
import com.nnm.bot.core.config.BotNotificationProperties;
import com.nnm.bot.core.config.ReplyProperties;
import com.nnm.bot.core.channel.constant.BotChannelStatus;
import com.nnm.bot.core.group.domain.BotGroup;
import com.nnm.bot.core.group.domain.BotGroupBot;
import com.nnm.bot.core.group.repository.BotGroupBotRepository;
import com.nnm.bot.core.group.repository.BotGroupRepository;
import com.nnm.bot.core.messaging.model.BotProactiveTarget;
import com.nnm.bot.core.plugin.response.DeliveryReport;
import com.nnm.bot.core.plugin.response.ResponsePlan;
import com.nnm.bot.core.plugin.response.ProactiveReplyDispatcher;
import io.github.rdt.exception.RdtQueueException;
import io.github.rdt.queue.RdtMessageSendManager;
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
import org.springframework.stereotype.Service;

/** 解析群发目标和资源并投递通知，隔离单条投递故障。 */
@Slf4j
@Service
public class BotGroupNotificationServiceImpl implements BotGroupNotificationService {
    @Resource
    private BotGroupRepository groups;
    @Resource
    private BotGroupBotRepository bindings;
    @Resource
    private BotChannelInstanceRepository instances;
    @Resource
    private RdtMessageSendManager messages;
    @Resource
    private GroupNotificationResultStore results;
    @Resource
    private BotNotificationProperties properties;
    @Resource
    private ReplyProperties replyLimits;
    @Resource
    private ClusterBotRuntime runtime;
    @Resource
    private ProactiveReplyDispatcher dispatcher;
    @Resource
    private NotificationResourceStorage resources;
    @Resource
    private NotificationCancellationStore cancellations;

    @Override
    public List<BotNotificationPreviewDTO> preview(long ownerId, BotGroupNotificationDTO request) {
        request.content().validate(replyLimits);
        request.content().resourceIds().forEach(id -> resources.owned(ownerId, id));
        return targets(request, resources.drafts(ownerId, request.content().resourceIds())).stream()
            .map(target -> new BotNotificationPreviewDTO(target.group().getId(), target.group().getName(),
                target.platform(), target.target() == null ? "" : target.target().botAccountId(),
                target.conversationId(), !target.plans().isEmpty(), target.reason(),
                target.plans().stream().map(plan -> new BotNotificationPreviewDTO.MessageDTO(plan.logicalMessage(),
                    plan.part(), plan.blocks().stream().map(block -> switch (block) {
                        case Text ignored -> "TEXT";
                        case Image ignored -> "IMAGE";
                        case Markdown ignored -> "MARKDOWN";
                        default -> throw new SystemException(CommandErrorCode.DELIVERY_PLAN_INVALID,
                            "Unsupported notification preview block");
                    }).toList(), plan.text(), markdownContent(plan),
                    plan.actions().stream()
                        .map(action -> new BotNotificationPreviewDTO.ActionDTO(action.action().label(),
                            action.action().value(), action.presentation()))
                        .toList()))
                    .toList()))
            .toList();
    }

    @Override
    public BotGroupNotificationReportDTO send(BotGroupNotificationDTO request, NotificationResourceManifest manifest,
        TaskProgressReporter reporter) throws InterruptedException {
        request.content().validate(replyLimits);
        List<DeliveryDTO> deliveries = new ArrayList<>();
        Map<UUID, DeliveryDTO> waiting = new LinkedHashMap<>();
        Instant expires = Instant.now().plus(properties.responseTimeout());
        for (Target selected : targets(request, manifest)) {
            DeliveryDTO delivery = new DeliveryDTO(selected.group().getId(), selected.group().getName(),
                selected.platform(), selected.conversationId(), GroupDeliveryStatus.IN_PROGRESS, "", null);
            if (cancellations.cancelled(manifest.submissionId())) {
                deliveries.add(outcome(delivery, GroupDeliveryStatus.CANCELLED, "通知已取消，未入队", null));
                continue;
            }
            if (selected.plans().isEmpty()) {
                deliveries.add(outcome(delivery, GroupDeliveryStatus.SKIPPED, selected.reason(), null));
                continue;
            }
            UUID id = UUID.nameUUIDFromBytes(
                (manifest.submissionId() + ":" + selected.target().identity()).getBytes(StandardCharsets.UTF_8));
            try {
                messages.send(new GroupNotificationMessage(
                    new GroupNotificationDTO(id, selected.target(), request.content(), manifest, expires)));
                waiting.put(id, delivery);
            } catch (RdtQueueException rejected) {
                String reason = switch (rejected.code()) {
                    case QUEUE_CAPACITY -> "通知队列已满";
                    case MESSAGE_TOO_LARGE -> "通知内容超过队列载荷限制";
                    default -> "通知入队失败";
                };
                deliveries.add(outcome(delivery, GroupDeliveryStatus.FAILED, reason, null));
                log.warn("Notification enqueue rejected submission={} target={} code={}", request.submissionId(), id,
                    rejected.code());
            }
        }
        int total = deliveries.size() + waiting.size();
        long deadline = System.nanoTime() + properties.responseTimeout().toNanos();
        while (!waiting.isEmpty() && System.nanoTime() < deadline) {
            results.findAll(waiting.keySet()).forEach((id, result) -> deliveries
                .add(outcome(waiting.remove(id), deliveryStatus(result.status()), result.message(), result.report())));
            reporter.report("SENDING", "等待各目标逐条发送结果", deliveries.size(), total);
            if (!waiting.isEmpty())
                Thread.sleep(properties.pollInterval());
        }
        waiting.values().forEach(
            target -> deliveries.add(outcome(target, GroupDeliveryStatus.UNKNOWN, "未取得最终结果，请核实后决定是否重试", null)));
        int succeeded = (int)deliveries.stream().filter(item -> item.status() == GroupDeliveryStatus.SUCCEEDED).count();
        int skipped = (int)deliveries.stream()
            .filter(
                item -> item.status() == GroupDeliveryStatus.SKIPPED || item.status() == GroupDeliveryStatus.CANCELLED)
            .count();
        reporter.report("COMPLETED", "通知任务结束", total, total);
        return new BotGroupNotificationReportDTO(succeeded, deliveries.size() - succeeded - skipped, skipped,
            List.copyOf(deliveries));
    }

    private List<Target> targets(BotGroupNotificationDTO request, NotificationResourceManifest manifest) {
        List<Long> ids = request.groupIds().stream().distinct().toList();
        BusinessAssert.isTrue(!ids.isEmpty() && ids.size() <= 200, BotManagementErrorCode.GROUP_SELECTION_INVALID);
        Map<Long, BotGroup> selected =
            groups.findAllById(ids).stream().collect(Collectors.toMap(BotGroup::getId, Function.identity()));
        BusinessAssert.isTrue(selected.size() == ids.size(), BotManagementErrorCode.GROUP_SELECTION_MISSING);
        List<BotGroupBot> candidates = bindings.findAllByGroup_IdInAndEnabledTrue(ids).stream()
            .sorted(Comparator.comparingInt(BotGroupBot::getReplyPriority).thenComparing(BotGroupBot::getId)).toList();
        Map<Long, BotChannelInstance> bots =
            instances.findAllById(candidates.stream().map(BotGroupBot::getBotInstanceId).distinct().toList()).stream()
                .collect(Collectors.toMap(BotChannelInstance::getId, Function.identity()));
        Map<BotChannelKey, BotChannelSnapshot> snapshots = runtime.snapshots(bots.values().stream()
            .map(bot -> new BotChannelKey(bot.getPlatform(), bot.getBotAccountId())).distinct().toList());
        Map<String, Target> destinations = new LinkedHashMap<>();
        HashSet<Long> represented = new HashSet<Long>();
        for (BotGroupBot binding : candidates) {
            BotGroup group = selected.get(binding.getGroupId());
            BotChannelInstance bot = bots.get(binding.getBotInstanceId());
            if (group == null || !group.isEnabled() || bot == null || !bot.isEnabled())
                continue;
            BotProactiveTarget target =
                new BotProactiveTarget(bot.getPlatform(), bot.getBotAccountId(), binding.getScopeKey(), List.of());
            represented.add(group.getId());
            Target existing = destinations.get(target.identity());
            if (existing != null && !existing.plans().isEmpty())
                continue;
            BotChannelSnapshot snapshot = snapshots.get(new BotChannelKey(bot.getPlatform(), bot.getBotAccountId()));
            List<ResponsePlan> plans = snapshot != null && snapshot.status() == BotChannelStatus.CONNECTED
                ? dispatcher.preview(target, request.content(), manifest) : List.of();
            destinations.put(target.identity(), new Target(group, bot.getPlatform().name(), binding.getScopeKey(),
                target, plans, plans.isEmpty() ? "没有在线且满足完整展示方案的机器人" : ""));
        }
        List<Target> result = new ArrayList<>(destinations.values());
        for (Long id : ids) {
            BotGroup group = selected.get(id);
            if (!represented.contains(id))
                result.add(new Target(group, "", "", null, List.of(), group.isEnabled() ? "没有可用群组绑定" : "群组已停用"));
        }
        return List.copyOf(result);
    }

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

    private record Target(BotGroup group, String platform, String conversationId, BotProactiveTarget target,
        List<ResponsePlan> plans, String reason) {
    }
}
