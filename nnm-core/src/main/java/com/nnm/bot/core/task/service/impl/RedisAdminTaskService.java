package com.nnm.bot.core.task.service.impl;

import cn.hutool.core.text.CharSequenceUtil;

import com.nnm.bot.common.constant.CommonErrorCode;
import com.nnm.bot.core.task.constant.TaskConstants.AdminTaskStatus;
import com.nnm.bot.common.error.BusinessException;
import com.nnm.bot.common.error.ExceptionCause;
import com.nnm.bot.common.error.SystemException;
import com.nnm.bot.core.task.constant.AdminTaskErrorCode;
import com.nnm.bot.core.task.service.AdminTaskCoordination;
import com.nnm.bot.core.task.event.AdminTaskFinishedEvent;
import com.nnm.bot.core.task.pojo.dto.AdminTaskDTO;
import com.nnm.bot.core.task.pojo.dto.AdminTaskSubmissionDTO;
import com.nnm.bot.core.task.service.AdminTaskService;
import com.nnm.bot.core.task.service.AdminTaskService.AdminTaskWork;
import com.nnm.bot.core.task.service.AdminTaskService.TaskSubscription;
import com.nnm.bot.core.task.service.TaskProgressReporter;
import com.nnm.bot.core.config.ClusterProperties;
import io.github.rdt.state.SharedStateStore;
import io.github.rdt.exception.RdtException;
import io.github.rdt.exception.RdtErrorCode;
import jakarta.annotation.Resource;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CancellationException;
import java.util.concurrent.Executor;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.atomic.AtomicBoolean;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler;
import org.springframework.stereotype.Service;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.beans.factory.annotation.Autowired;

/** 共享任务快照，不共享 Java 闭包；执行进程崩溃后报告失败，不盲目重放。 */
@Slf4j
@Service
public class RedisAdminTaskService implements AdminTaskService {
    @Resource
    private SharedStateStore sharedStateStore;
    @Resource
    private AdminTaskCoordination adminTaskCoordination;
    @Resource
    private ClusterProperties clusterProperties;
    /** 执行已经取得调度资格的管理任务。 */
    @Resource(name = "adminTaskExecutor")
    private Executor adminTaskExecutor;
    /** 慢客户端只占写入额度，进度轮询继续运行。 */
    @Resource(name = "botStatusSseExecutor")
    private Executor progressWriter;
    private final ConcurrentHashMap<UUID, ProgressGroup> progressGroups = new ConcurrentHashMap<>();
    @Resource(name = "taskScheduler")
    private ThreadPoolTaskScheduler threadPoolTaskScheduler;
    // 独立模块可订阅终态以持久化通知；不让 core 反向依赖 admin。
    @Autowired(required = false)
    private ApplicationEventPublisher applicationEventPublisher;
    private final AtomicInteger subscribers = new AtomicInteger();

    /**
     * 提交后台任务提交。
     *
     * @param type 类型
     * @param permission 权限
     * @param work 由当前流程调用的业务回调
     * @return 后台任务提交
     */
    @Override
    public AdminTaskSubmissionDTO submit(String type, String permission, AdminTaskWork work) {
        if (type == null || CharSequenceUtil.isBlank(type) || permission == null || CharSequenceUtil.isBlank(permission)
            || work == null) {
            throw new IllegalArgumentException("Task type, permission and work are required");
        }
        // 预留成功后再提交，拒绝时将已发布的任务转为明确失败。
        Reservation reservation = adminTaskCoordination.reserve(type, () -> {
            Optional<UUID> active = findActive(type);
            if (active.isPresent())
                return new Reservation(active.get(), false);
            UUID id = UUID.randomUUID();
            save(new StoredTask(permission, Instant.now().plus(clusterProperties.taskTimeout()),
                createTaskEvent(id, type, AdminTaskStatus.QUEUED, "QUEUED", "任务已排队", 0, 0, null, null, null, 1)));
            sharedStateStore.put("admin-task-active:" + type, id,
                clusterProperties.taskTimeout().plus(clusterProperties.taskRetention()));
            log.info("管理端任务已提交, type={}, taskId={}, mode=redis", type, id);
            return new Reservation(id, true);
        });
        if (reservation.created()) {
            try {
                adminTaskExecutor.execute(() -> execute(reservation.id(), work));
            } catch (RejectedExecutionException rejected) {
                BusinessException busy = new BusinessException(CommonErrorCode.TASK_LIMIT_REACHED);
                fail(reservation.id(), busy);
                throw busy;
            } catch (RuntimeException exception) {
                log.warn("管理端任务提交失败, type={}, taskId={}, mode=redis", type, reservation.id(), exception);
                fail(reservation.id(), exception);
                throw exception;
            }
        }
        return new AdminTaskSubmissionDTO(reservation.id(), type);
    }

    /**
     * 查找Redis后台任务。
     *
     * @param id 当前业务对象的唯一标识
     * @return 匹配到的结果，找不到时为空
     */
    @Override
    public Optional<AdminTaskDTO> find(UUID id) {
        return load(id).map(this::expireIfNecessary).map(StoredTask::event);
    }

    /**
     * 返回必需的权限。
     *
     * @param id 当前业务对象的唯一标识
     * @return 匹配到的结果，找不到时为空
     */
    @Override
    public Optional<String> requiredPermission(UUID id) {
        return load(id).map(StoredTask::permission);
    }

    /**
     * 查找有效。
     *
     * @param type 类型
     * @return 匹配到的结果，找不到时为空
     */
    @Override
    public Optional<UUID> findActive(String type) {
        return sharedStateStore.<UUID>get("admin-task-active:" + type, UUID.class).flatMap(this::find)
            .filter(RedisAdminTaskService::isActiveTask).map(AdminTaskDTO::taskId);
    }

    /**
     * 处理取消相关状态。
     *
     * @param id 当前业务对象的唯一标识
     */
    @Override
    public void cancel(UUID id) {
        StoredTask task = load(id).orElseThrow(() -> new BusinessException(AdminTaskErrorCode.EXPIRED));
        adminTaskCoordination.reserve(task.event().taskType(), () -> {
            if (find(id).filter(RedisAdminTaskService::isActiveTask).isPresent()) {
                // 不提前改变状态或清除活动索引：正在运行的 worker 必须先停止。
                sharedStateStore.put("admin-task-cancel:" + id, true,
                    clusterProperties.taskTimeout().plus(clusterProperties.taskRetention()));
            }
            return null;
        });
    }

    /**
     * 校验已取消。
     *
     * @param id 当前业务对象的唯一标识
     */
    private void checkCancelled(UUID id) {
        if (sharedStateStore.<Boolean>get("admin-task-cancel:" + id, Boolean.class).orElse(false)) {
            throw new CancellationException("管理员已取消任务");
        }
    }

    /**
     * 建立任务进度订阅，并持续交付状态更新。
     *
     * @param id 当前业务对象的唯一标识
     * @param listener 监听器
     * @return 任务订阅
     */
    @Override
    public TaskSubscription subscribe(UUID id, Consumer<AdminTaskDTO> listener) {
        if (listener == null)
            throw new IllegalArgumentException("listener is required");
        AdminTaskDTO initial = find(id).orElseThrow(() -> new BusinessException(AdminTaskErrorCode.EXPIRED));
        if (subscribers.incrementAndGet() > clusterProperties.maxTaskSubscriptions()) {
            subscribers.decrementAndGet();
            throw new BusinessException(CommonErrorCode.TASK_LIMIT_REACHED);
        }
        ProgressSubscription subscription = new ProgressSubscription(id, listener);
        try {
            progressGroups.compute(id, (taskId, group) -> {
                ProgressGroup current = group == null ? new ProgressGroup(taskId) : group;
                current.listeners.add(subscription);
                return current;
            });
            subscription.offer(initial);
            return subscription::close;
        } catch (RuntimeException exception) {
            subscription.close();
            throw exception;
        }
    }

    /**
     * 执行Redis后台任务。
     *
     * @param id 当前业务对象的唯一标识
     * @param work 由当前流程调用的业务回调
     */
    private void execute(UUID id, AdminTaskWork work) {
        long startedAt = System.nanoTime();
        String taskType = load(id).map(task -> task.event().taskType()).orElse("unknown");
        log.info("管理端任务开始执行, type={}, taskId={}, mode=redis", taskType, id);
        try {
            boolean completed = executeWork(id, work);
            if (completed) {
                log.info("管理端任务执行完成, type={}, taskId={}, mode=redis, elapsedMs={}", taskType, id,
                    elapsedMillis(startedAt));
            } else {
                log.warn("管理端任务未获得执行锁, type={}, taskId={}, mode=redis, elapsedMs={}", taskType, id,
                    elapsedMillis(startedAt));
            }
        } catch (CancellationException cancelled) {
            update(id, AdminTaskStatus.CANCELLED, "CANCELLED", "任务已取消", 0, 0, null, null, null);
            log.info("管理端任务已取消, type={}, taskId={}", taskType, id);
        } catch (Exception | LinkageError failure) {
            try {
                fail(id, failure);
            } catch (RuntimeException unavailable) {
                log.warn("Cannot persist failure; task will time out: {}", id, unavailable);
            }
            log.warn("管理端任务执行失败, type={}, taskId={}, mode=redis, elapsedMs={}", taskType, id, elapsedMillis(startedAt),
                failure);
        }
    }

    /**
     * 执行工作项。
     *
     * @param id 当前业务对象的唯一标识
     * @param work 由当前流程调用的业务回调
     * @return 返回可空的判定结果
     * @throws Exception 底层操作失败且无法在本层恢复
     */
    private boolean executeWork(UUID id, AdminTaskWork work) throws Exception {
        StoredTask task = load(id).orElseThrow();
        try {
            adminTaskCoordination.execute(task.event().taskType(), () -> {
                if (find(id).filter(RedisAdminTaskService::isActiveTask).isEmpty()) {
                    return null;
                }
                checkCancelled(id);
                update(id, AdminTaskStatus.RUNNING, "RUNNING", "任务开始执行", 0, 0, null, null, null);
                Object result = work.execute((stage, message, current, total) -> {
                    checkCancelled(id);
                    update(id, AdminTaskStatus.RUNNING, stage, message, current, total, null, null, null);
                });
                checkCancelled(id);
                update(id, AdminTaskStatus.COMPLETED, "COMPLETED", "任务执行完成", 1, 1, result, null, null);
                // 若取消与最终完成竞争，下一次冲突检查将检查任务及已经生成的预览。
                return null;
            });
            return true;
        } catch (RdtException exception) {
            if (exception.code() != RdtErrorCode.LOCK_TIMEOUT)
                throw exception;
            fail(id, new BusinessException(CommonErrorCode.TASK_LIMIT_REACHED));
            return false;
        }
    }

    /**
     * 处理{@code fail}相关状态。
     *
     * @param id 当前业务对象的唯一标识
     * @param failure 触发本次处理的异常或失败原因
     */
    private void fail(UUID id, Throwable failure) {
        Throwable cause = ExceptionCause.unwrap(failure);
        int code = CommonErrorCode.SYSTEM_ERROR.getCode();
        String message = CommonErrorCode.SYSTEM_ERROR.getMessage();
        String type = "SYSTEM";
        if (cause instanceof BusinessException business) {
            code = business.getCode();
            message = business.getMessage();
            type = "BUSINESS";
        } else if (cause instanceof SystemException system) {
            code = system.getCode();
            message = system.getDescription();
        }
        update(id, AdminTaskStatus.FAILED, "FAILED", message, 0, 0, null, code, type);
    }

    /**
     * 更新Redis后台任务。
     *
     * @param id 当前业务对象的唯一标识
     * @param status 状态
     * @param stage 阶段
     * @param message 消息
     * @param current 当前
     * @param total 合计
     * @param result 结果
     * @param code 协议或业务定义中的编码
     * @param errorType 错误类型
     */
    private void update(UUID id, AdminTaskStatus status, String stage, String message, long current, long total,
        Object result, Integer code, String errorType) {
        StoredTask task = load(id).orElseThrow();
        AdminTaskDTO published = adminTaskCoordination.reserve(task.event().taskType(), () -> {
            StoredTask latest = load(id).orElseThrow();
            StoredTask currentTask = expireIfNecessary(latest);
            if (!isActiveTask(currentTask.event())) {
                return null;
            }
            Instant deadline = Instant.now().plus(clusterProperties.taskTimeout());
            AdminTaskDTO nextEvent = createTaskEvent(id, currentTask.event().taskType(), status, stage, message,
                current, total, result, code, errorType, currentTask.event().sequence() + 1);
            save(new StoredTask(currentTask.permission(), deadline, nextEvent));
            if (isActiveTask(status)) {
                refreshActive(currentTask.event().taskType(), id);
            } else {
                clearActive(currentTask.event().taskType(), id);
            }
            return isActiveTask(status) ? null : nextEvent;
        });
        if (published != null && applicationEventPublisher != null) {
            try {
                applicationEventPublisher.publishEvent(new AdminTaskFinishedEvent(published, task.permission()));
            } catch (RuntimeException exception) {
                // 任务状态已经落 Redis；通知失败不能将业务成功回滚成任务失败。
                log.warn("管理任务终态通知发布失败, taskId={}", id, exception);
            }
        }
    }

    /**
     * 将超过生命周期的任务收敛到可报告的过期状态。
     *
     * @param task 任务
     * @return {@code Stored}任务
     */
    private StoredTask expireIfNecessary(StoredTask task) {
        if (!isActiveTask(task.event()) || !Instant.now().isAfter(task.deadline())) {
            return task;
        }
        return adminTaskCoordination.reserve(task.event().taskType(), () -> {
            StoredTask latest = load(task.event().taskId()).orElse(task);
            if (!isActiveTask(latest.event()) || !Instant.now().isAfter(latest.deadline())) {
                return latest;
            }
            AdminTaskDTO timeout = createTaskEvent(latest.event().taskId(), latest.event().taskType(),
                AdminTaskStatus.FAILED, "TIMED_OUT", "执行节点失联或任务超过时限，请核对业务结果后重试", 0, 0, null,
                CommonErrorCode.SYSTEM_ERROR.getCode(), "SYSTEM", latest.event().sequence() + 1);
            StoredTask expired = new StoredTask(latest.permission(), latest.deadline(), timeout);
            save(expired);
            clearActive(latest.event().taskType(), latest.event().taskId());
            log.warn("管理端任务已超时, type={}, taskId={}, deadline={}", latest.event().taskType(), latest.event().taskId(),
                latest.deadline());
            return expired;
        });
    }

    /**
     * 按任务身份清理活动任务索引。
     *
     * @param type 类型
     * @param taskId 任务标识
     */
    private void clearActive(String type, UUID taskId) {
        if (sharedStateStore.<UUID>get("admin-task-active:" + type, UUID.class).filter(taskId::equals).isPresent()) {
            sharedStateStore.evict("admin-task-active:" + type);
        }
    }

    /**
     * 维护仍在执行的管理任务索引。
     *
     * @param type 类型
     * @param taskId 任务标识
     */
    private void refreshActive(String type, UUID taskId) {
        sharedStateStore.put("admin-task-active:" + type, taskId,
            clusterProperties.taskTimeout().plus(clusterProperties.taskRetention()));
    }

    /**
     * 加载Redis后台任务。
     *
     * @param id 当前业务对象的唯一标识
     * @return 匹配到的结果，找不到时为空
     */
    private Optional<StoredTask> load(UUID id) {
        return sharedStateStore.get("admin-task:" + id, StoredTask.class);
    }

    /**
     * 保存Redis后台任务。
     *
     * @param task 任务
     */
    private void save(StoredTask task) {
        sharedStateStore.put("admin-task:" + task.event().taskId(), task,
            clusterProperties.taskRetention().plus(clusterProperties.taskTimeout()));
    }

    /**
     * 计算或读取耗时（毫秒）。
     *
     * @param startedAt 开始时刻时间
     * @return 截至当前的耗时（毫秒）
     */
    private static long elapsedMillis(long startedAt) {
        return Duration.ofNanos(System.nanoTime() - startedAt).toMillis();
    }

    /**
     * 判断管理任务是否处于等待执行或正在执行的活动状态。
     *
     * @param event 事件
     * @return 管理任务是否处于等待执行或正在执行的活动状态
     */
    private static boolean isActiveTask(AdminTaskDTO event) {
        return event.status() == AdminTaskStatus.QUEUED || event.status() == AdminTaskStatus.RUNNING;
    }

    /**
     * 判断管理任务是否处于等待执行或正在执行的活动状态。
     *
     * @param status 状态
     * @return 管理任务是否处于等待执行或正在执行的活动状态
     */
    private static boolean isActiveTask(AdminTaskStatus status) {
        return status == AdminTaskStatus.QUEUED || status == AdminTaskStatus.RUNNING;
    }

    /**
     * 根据任务状态、进度和序号构造一条管理端任务事件。
     *
     * @param id 当前业务对象的唯一标识
     * @param type 类型
     * @param status 状态
     * @param stage 阶段
     * @param message 消息
     * @param current 当前
     * @param total 合计
     * @param result 结果
     * @param code 协议或业务定义中的编码
     * @param errorType 错误类型
     * @param sequence 序号
     * @return 后台任务
     */
    private static AdminTaskDTO createTaskEvent(UUID id, String type, AdminTaskStatus status, String stage,
        String message, long current, long total, Object result, Integer code, String errorType, long sequence) {
        int percent = total <= 0 ? 0 : (int)Math.max(0, Math.min(100, 100.0 * current / total));
        return new AdminTaskDTO(id, type, status, stage, message, Math.max(0, current), Math.max(0, total),
            status == AdminTaskStatus.COMPLETED ? 100 : percent, result,
            status == AdminTaskStatus.FAILED ? message : null, code, errorType, sequence, Instant.now());
    }

    public record StoredTask(String permission, Instant deadline, AdminTaskDTO event) {
    }

    private record Reservation(UUID id, boolean created) {
    }

    /** 同一节点的多个页面共用一次任务读取。注册和最后一次取消按任务 ID 串行化。 */
    private final class ProgressGroup {
        private final UUID id;
        private final CopyOnWriteArrayList<ProgressSubscription> listeners = new CopyOnWriteArrayList<>();
        private final ScheduledFuture<?> future;

        /** 首次事件由订阅入口提供，首次轮询延后一个间隔。 */
        private ProgressGroup(UUID id) {
            this.id = id;
            Duration interval = clusterProperties.taskPollInterval();
            future = threadPoolTaskScheduler.scheduleWithFixedDelay(this::poll, Instant.now().plus(interval), interval);
        }

        /** 短时读取失败保留订阅，快照过期时释放订阅。 */
        private void poll() {
            try {
                find(id).ifPresentOrElse(event -> listeners.forEach(listener -> listener.offer(event)),
                    () -> listeners.forEach(ProgressSubscription::close));
            } catch (RuntimeException failure) {
                log.debug("任务进度读取失败, taskId={}", id, failure);
            }
        }
    }

    /** 每个连接只允许一次在途写入，慢连接恢复后从最新快照继续。 */
    private final class ProgressSubscription {
        private final UUID id;
        private final Consumer<AdminTaskDTO> listener;
        private final AtomicBoolean closed = new AtomicBoolean();
        private final AtomicBoolean writing = new AtomicBoolean();
        private volatile long sequence = -1;

        /** 绑定当前任务和连接的发送回调。 */
        private ProgressSubscription(UUID id, Consumer<AdminTaskDTO> listener) {
            this.id = id;
            this.listener = listener;
        }

        /** 写入池满时保留旧序号，下轮轮询仍会补发最新状态和终态。 */
        private void offer(AdminTaskDTO event) {
            if (closed.get() || event.sequence() <= sequence || !writing.compareAndSet(false, true)) {
                return;
            }
            try {
                progressWriter.execute(() -> deliver(event));
            } catch (RejectedExecutionException busy) {
                writing.set(false);
            }
        }

        /** 初次快照和轮询可能交错，写入前再次核对序号。 */
        private void deliver(AdminTaskDTO event) {
            try {
                if (!closed.get() && event.sequence() > sequence) {
                    listener.accept(event);
                    sequence = event.sequence();
                    if (!isActiveTask(event)) {
                        close();
                    }
                }
            } catch (RuntimeException failure) {
                log.debug("任务进度发送失败, taskId={}", id, failure);
                close();
            } finally {
                writing.set(false);
            }
        }

        /** 最后一个连接关闭时移除定时器，重复清理只归还一次订阅名额。 */
        private void close() {
            if (!closed.compareAndSet(false, true)) {
                return;
            }
            subscribers.decrementAndGet();
            progressGroups.computeIfPresent(id, (taskId, group) -> {
                group.listeners.remove(this);
                if (group.listeners.isEmpty()) {
                    group.future.cancel(false);
                    return null;
                }
                return group;
            });
        }
    }
}
