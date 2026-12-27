package com.nnm.bot.admin.service.bot.notification.impl;

import com.nnm.bot.admin.constant.bot.notification.BotNotificationConstants;
import com.nnm.bot.admin.constant.bot.notification.BotNotificationConstants.GroupDeliveryStatus;
import com.nnm.bot.admin.constant.bot.BotManagementErrorCode;
import com.nnm.bot.admin.pojo.dto.bot.notification.BotGroupNotificationReportDTO;
import com.nnm.bot.core.task.pojo.dto.AdminTaskSubmissionDTO;
import com.nnm.bot.core.mq.message.notification.NotificationResourceManifest;
import cn.dev33.satoken.stp.StpUtil;
import com.nnm.bot.admin.config.NotificationJobProperties;
import com.nnm.bot.admin.pojo.entity.bot.notification.BotNotificationJob;
import com.nnm.bot.admin.constant.bot.notification.BotNotificationConstants.JobStatus;
import com.nnm.bot.admin.pojo.dto.bot.notification.BotGroupNotificationDTO;
import com.nnm.bot.admin.pojo.dto.bot.notification.BotNotificationJobDTO;
import com.nnm.bot.admin.repository.bot.notification.BotNotificationJobRepository;
import com.nnm.bot.admin.repository.system.SysUserRepository;
import com.nnm.bot.admin.service.bot.notification.BotGroupNotificationService;
import com.nnm.bot.admin.service.bot.notification.BotNotificationJobService;
import com.nnm.bot.admin.service.system.OperationAuditService;
import com.nnm.bot.admin.service.bot.notification.BotNotificationStateService;
import com.nnm.bot.core.task.service.AdminTaskService;
import com.nnm.bot.common.validation.BusinessAssert;
import com.nnm.bot.core.channel.notification.store.NotificationCancellationStore;
import com.nnm.bot.core.channel.notification.store.NotificationResourceStorage;
import com.nnm.bot.core.config.BotNotificationProperties;
import com.nnm.bot.core.plugin.constant.CommandDeliveryConstants.DeliveryStatus;
import com.nnm.bot.core.task.service.AdminTaskCoordination;
import io.github.rdt.schedule.ScheduledTaskTemplate;
import jakarta.annotation.Resource;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/** 协调异步群发任务的提交、认领、取消和状态推进。 */
@Slf4j
@Service
public class BotNotificationJobServiceImpl implements BotNotificationJobService {
    private static final List<JobStatus> ACTIVE =
        List.of(JobStatus.SCHEDULED, JobStatus.SUBMITTING, JobStatus.RUNNING, JobStatus.CANCEL_REQUESTED);
    /** 分布式调度未启用时不创建额外的本地派发器。 */
    @Resource
    private ObjectProvider<ScheduledTaskTemplate> scheduledTaskTemplateProvider;
    @Resource
    private BotNotificationJobRepository botNotificationJobRepository;
    @Resource
    private BotNotificationStateService botNotificationStateService;
    @Resource
    private BotGroupNotificationService botGroupNotificationService;
    @Resource
    private NotificationResourceStorage notificationResourceStorage;
    @Resource
    private NotificationCancellationStore notificationCancellationStore;
    @Resource
    private AdminTaskService adminTaskService;
    @Resource
    private AdminTaskCoordination adminTaskCoordination;
    @Resource
    private NotificationJobProperties notificationJobProperties;
    @Resource
    private BotNotificationProperties botNotificationProperties;
    @Resource
    private SysUserRepository sysUserRepository;
    @Resource
    private OperationAuditService operationAuditService;

    /**
     * 提交机器人预约通知作业。
     *
     * @param ownerId 所有者标识
     * @param botGroupNotification 机器人业务群通知
     * @return 机器人预约通知作业
     */
    @Override
    public BotNotificationJobDTO submit(long ownerId, BotGroupNotificationDTO botGroupNotification) {
        BusinessAssert.notNull(botGroupNotification.submissionId(), BotManagementErrorCode.SUBMISSION_ID_REQUIRED);
        UUID id = UUID
            .nameUUIDFromBytes((ownerId + ":" + botGroupNotification.submissionId()).getBytes(StandardCharsets.UTF_8));
        BotNotificationJob botNotificationJob = adminTaskCoordination.reserve("notification-owner:" + ownerId, () -> {
            BotNotificationJob existing = botNotificationJobRepository.findById(id).orElse(null);
            if (existing != null) {
                BusinessAssert.isTrue(
                    existing.getOwnerId() == ownerId && existing.getRequest().equals(botGroupNotification),
                    BotManagementErrorCode.SUBMISSION_CONFLICT);
                return existing;
            }
            Instant now = Instant.now();
            Instant due = botGroupNotification.scheduledAt() == null ? now : botGroupNotification.scheduledAt();
            BusinessAssert.isTrue(botGroupNotification.scheduledAt() == null || due.isAfter(now),
                BotManagementErrorCode.SCHEDULE_IN_PAST);
            BusinessAssert.isTrue(!due.isAfter(now.plus(botNotificationProperties.maxScheduleDelay())),
                BotManagementErrorCode.SCHEDULE_OUT_OF_RANGE);
            BusinessAssert.isTrue(botNotificationJobRepository.countByOwnerIdAndStatusIn(ownerId,
                ACTIVE) < notificationJobProperties.getMaxPendingPerUser(),
                BotManagementErrorCode.NOTIFICATION_CAPACITY_REACHED);
            botGroupNotificationService.preview(ownerId, botGroupNotification);
            NotificationResourceManifest manifest = notificationResourceStorage.retain(ownerId, id,
                botGroupNotification.content().resourceIds(), due.plus(botNotificationProperties.resourceRetention()));
            BotNotificationJob created = new BotNotificationJob();
            created.setId(id);
            created.setOwnerId(ownerId);
            created.setRequest(botGroupNotification);
            created.setResources(manifest);
            created.setScheduledAt(due);
            created.setStatus(JobStatus.SCHEDULED);
            created.setCreatedAt(now);
            created.setUpdatedAt(now);
            try {
                return botNotificationJobRepository.saveAndFlush(created);
            } catch (RuntimeException failure) {
                // 没有持久化任务的资源仍由有界保留期回收；不冒险删除提交结果未知的资源。
                log.error("Notification job persistence failed id={} owner={}", id, ownerId, failure);
                throw failure;
            }
        });
        if (botGroupNotification.scheduledAt() != null && botNotificationJob.getStatus() == JobStatus.SCHEDULED)
            wakeAfterCommit(botNotificationJob.getScheduledAt());
        auditSafely(ownerId, "BOT_NOTIFICATION_SUBMIT", botNotificationJob.getId(),
            "提交通知任务 status=" + botNotificationJob.getStatus() + " scheduledAt=" + botNotificationJob.getScheduledAt()
                + " groups=" + botGroupNotification.groupIds() + " " + contentSummary(botGroupNotification)
                + " composition=" + botGroupNotification.content().composition() + " interaction="
                + botGroupNotification.content().interaction());
        if (botGroupNotification.scheduledAt() == null && botNotificationJob.getStatus() == JobStatus.SCHEDULED)
            dispatch(botNotificationJob.getId());
        return item(botNotificationJobRepository.findById(id).orElseThrow());
    }

    /**
     * list机器人预约通知作业。
     *
     * @param ownerId 所有者标识
     * @return 匹配到的机器人预约通知作业DTO列表
     */
    @Override
    public List<BotNotificationJobDTO> list(long ownerId) {
        return botNotificationJobRepository.findTop100ByOwnerIdOrderByCreatedAtDesc(ownerId).stream().map(this::item)
            .toList();
    }

    /**
     * 返回取消。
     *
     * @param ownerId 所有者标识
     * @param id 目标机器人预约通知作业的标识
     * @return 机器人预约通知作业
     */
    @Override
    public BotNotificationJobDTO cancel(long ownerId, UUID id) {
        BotNotificationJob result = botNotificationStateService.update(id, job -> {
            BusinessAssert.isTrue(job.getOwnerId() == ownerId, BotManagementErrorCode.NOTIFICATION_FORBIDDEN);
            if (job.getStatus().terminal())
                return;
            // 先发布取消，再提交 DB；任一节点读取失败会阻止新的平台发送。
            notificationCancellationStore.cancel(job.getId(), job.getResources().expiresAt());
            job.setStatus(job.getStatus() == JobStatus.SCHEDULED ? JobStatus.CANCELLED : JobStatus.CANCEL_REQUESTED);
        });
        auditSafely(ownerId, "BOT_NOTIFICATION_CANCEL", result.getId(),
            "取消通知任务 status=" + result.getStatus() + " groups=" + result.getRequest().groupIds());
        return item(result);
    }

    /** 数据库提交后再唤醒，避免其他实例先读取到未提交的空结果。 */
    private void wakeAfterCommit(Instant scheduledAt) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            wake(scheduledAt);
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            /** 提交失败或回滚时不产生调度提示。 */
            @Override
            public void afterCommit() {
                wake(scheduledAt);
            }
        });
    }

    /** 唤醒只提前检查，实际投递以数据库状态和行锁为准。 */
    private void wake(Instant scheduledAt) {
        try {
            ScheduledTaskTemplate scheduler = scheduledTaskTemplateProvider.getIfAvailable();
            if (scheduler != null && !scheduler.wakeAt(BotNotificationConstants.DISPATCH_TASK, scheduledAt))
                log.warn("预约通知唤醒未生效，等待周期补偿");
        } catch (RuntimeException failure) {
            log.warn("预约通知唤醒失败，保留数据库记录并等待周期补偿", failure);
        }
    }

    /** 重启后从数据库恢复最近的预约时间，各实例的提示由 RDT 合并。 */
    @EventListener(ApplicationReadyEvent.class)
    public void restoreSchedule() {
        if (scheduledTaskTemplateProvider.getIfAvailable() != null)
            botNotificationJobRepository.earliestScheduledAt(JobStatus.SCHEDULED).ifPresent(this::wake);
    }

    /** 认领已到触发时间的预约通知并逐项派发。 */
    @Override
    public void dispatchDue() {
        Instant now = Instant.now();
        for (BotNotificationJob job : botNotificationJobRepository
            .findTop50ByStatusAndScheduledAtLessThanEqualOrderByScheduledAtAsc(JobStatus.SCHEDULED, now)) {
            try {
                dispatch(job.getId());
            } catch (RuntimeException failure) {
                log.error("Notification due dispatch failed id={}", job.getId(), failure);
            }
        }
        // 多个预约共用一个最早时间。取消、批量派发或个别认领失败后重新读取下一批。
        restoreSchedule();
        for (BotNotificationJob job : botNotificationJobRepository.findTop50ByStatusInAndUpdatedAtBefore(
            List.of(JobStatus.SUBMITTING, JobStatus.RUNNING, JobStatus.CANCEL_REQUESTED),
            now.minus(notificationJobProperties.getStaleTimeout()))) {
            try {
                botNotificationStateService.update(job.getId(), current -> {
                    if (current.getStatus().terminal()
                        || !current.getUpdatedAt().isBefore(now.minus(notificationJobProperties.getStaleTimeout())))
                        return;
                    current.setStatus(JobStatus.UNKNOWN);
                    current.setError("未取得任务最终结果，不自动重新提交；请核实群消息及逐目标回执");
                });
            } catch (RuntimeException failure) {
                log.error("Notification stale reconciliation failed id={}", job.getId(), failure);
            }
        }
        for (BotNotificationJob job : botNotificationJobRepository.findTop50ByStatusInAndUpdatedAtBefore(
            List.of(JobStatus.COMPLETED, JobStatus.CANCELLED, JobStatus.FAILED, JobStatus.UNKNOWN),
            now.minus(notificationJobProperties.getHistoryRetention()))) {
            try {
                if (job.getResources().expiresAt().isBefore(now))
                    botNotificationJobRepository.deleteById(job.getId());
            } catch (RuntimeException failure) {
                log.error("Notification history cleanup failed id={}", job.getId(), failure);
            }
        }
    }

    /**
     * 派发机器人预约通知作业。
     *
     * @param id 目标机器人预约通知作业的标识
     */
    private void dispatch(UUID id) {
        // DB 行锁原子认领；提交前落 SUBMITTING，进程崩溃后只标未知，不重放外部副作用。
        boolean[] claimed = {false};
        BotNotificationJob job = botNotificationStateService.update(id, current -> {
            if (current.getStatus() != JobStatus.SCHEDULED || current.getScheduledAt().isAfter(Instant.now()))
                return;
            if (current.getScheduledAt().plus(notificationJobProperties.getDispatchGrace()).isBefore(Instant.now())) {
                current.setStatus(JobStatus.FAILED);
                current.setError("已超过定时发送允许的补发窗口，未自动补发");
                return;
            }
            if (!sysUserRepository.existsByIdAndEnabledTrue(current.getOwnerId())
                || !StpUtil.hasPermission(current.getOwnerId(), "bot:notification:send")) {
                current.setStatus(JobStatus.FAILED);
                current.setError("发起人已停用或发送权限已撤销");
                return;
            }
            current.setStatus(JobStatus.SUBMITTING);
            claimed[0] = true;
        });
        if (!claimed[0])
            return;
        try {
            AdminTaskSubmissionDTO task =
                adminTaskService.submit("BOT_GROUP_NOTIFICATION:" + id, "bot:notification:send", reporter -> {
                    try {
                        BotGroupNotificationReportDTO report =
                            botGroupNotificationService.send(job.getRequest(), job.getResources(), reporter);
                        botNotificationStateService.update(id, current -> {
                            current.setReport(report);
                            boolean unknown = report.deliveries().stream()
                                .anyMatch(delivery -> delivery.status() == GroupDeliveryStatus.UNKNOWN
                                    || delivery.report() != null && delivery.report().items().stream()
                                        .anyMatch(item -> item.status() == DeliveryStatus.UNKNOWN));
                            current.setStatus(
                                unknown ? JobStatus.UNKNOWN : current.getStatus() == JobStatus.CANCEL_REQUESTED
                                    ? JobStatus.CANCELLED : JobStatus.COMPLETED);
                            if (unknown)
                                current.setError("部分平台发送结果未知，请核对逐目标回执；不会自动重发");
                        });
                        try {
                            botNotificationJobRepository.findById(id)
                                .ifPresent(current -> auditSafely(current.getOwnerId(), "BOT_NOTIFICATION_RESULT", id,
                                    "status=" + current.getStatus() + " groups=" + current.getRequest().groupIds()
                                        + " deliveries=" + (report == null ? 0 : report.deliveries().size())));
                        } catch (RuntimeException auditLookupFailure) {
                            log.warn("Notification result audit lookup failed id={}", id, auditLookupFailure);
                        }
                        return report;
                    } catch (Exception failure) {
                        recordUnknown(id, "执行未取得完整结果，不自动重发", failure);
                        throw failure;
                    }
                });
            botNotificationStateService.update(id, current -> {
                current.setTaskId(task.taskId());
                if (current.getStatus() == JobStatus.SUBMITTING)
                    current.setStatus(JobStatus.RUNNING);
            });
        } catch (RuntimeException failure) {
            recordUnknown(id, "提交或记录任务结果失败，不自动重新提交", failure);
            throw failure;
        }
    }

    /**
     * 记录无法判定平台是否已接收的投递尝试。
     *
     * @param id 目标机器人预约通知作业的标识
     * @param reason 原因
     * @param failure 触发本次处理的异常或失败原因
     */
    private void recordUnknown(UUID id, String reason, Exception failure) {
        try {
            botNotificationStateService.update(id, current -> {
                if (!current.getStatus().terminal()) {
                    current.setStatus(JobStatus.UNKNOWN);
                    current.setError(reason);
                }
            });
        } catch (RuntimeException persistenceFailure) {
            failure.addSuppressed(persistenceFailure);
        }
    }

    /**
     * 返回条目。
     *
     * @param job 作业
     * @return 机器人预约通知作业
     */
    private BotNotificationJobDTO item(BotNotificationJob job) {
        return new BotNotificationJobDTO(job.getId(), job.getStatus(), job.getScheduledAt(), job.getTaskId(),
            job.getRequest().groupIds(), job.getReport(), job.getError());
    }

    /**
     * 提取供管理端展示的通知内容摘要。
     *
     * @param botGroupNotificationDTO 业务输入中的机器人业务群通知
     * @return 内容摘要文本
     */
    private String contentSummary(BotGroupNotificationDTO botGroupNotificationDTO) {
        int blocks =
            botGroupNotificationDTO.content().messages().stream().mapToInt(message -> message.blocks().size()).sum();
        int actions =
            botGroupNotificationDTO.content().messages().stream().mapToInt(message -> message.actions().size()).sum();
        return "messages=" + botGroupNotificationDTO.content().messages().size() + " blocks=" + blocks + " actions="
            + actions + " mentionAll=" + botGroupNotificationDTO.mentionAll();
    }

    /**
     * 记录通知操作审计，隔离日志写入失败。
     *
     * @param ownerId 所有者标识
     * @param action 由当前流程调用的业务回调
     * @param id 目标机器人预约通知作业的标识
     * @param detail 明细
     */
    private void auditSafely(long ownerId, String action, UUID id, String detail) {
        try {
            operationAuditService.recordForOperator(ownerId, action, "BOT_NOTIFICATION_JOB", id, detail);
        } catch (RuntimeException failure) {
            log.warn("Notification audit record failed id={} action={}", id, action, failure);
        }
    }
}
