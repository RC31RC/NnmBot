package com.nnm.bot.admin.controller;

import com.nnm.bot.core.task.service.AdminTaskService.TaskSubscription;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter.SseEventBuilder;
import cn.dev33.satoken.stp.StpUtil;
import com.nnm.bot.common.response.ApiResponse;
import com.nnm.bot.common.error.BusinessException;
import com.nnm.bot.core.task.constant.AdminTaskErrorCode;
import com.nnm.bot.core.task.pojo.dto.AdminTaskDTO;
import com.nnm.bot.core.task.service.AdminTaskService;
import com.nnm.bot.core.task.constant.TaskConstants.AdminTaskStatus;
import com.nnm.bot.admin.pojo.vo.task.AdminTaskVO;
import com.nnm.bot.common.web.EmptyDTO;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.time.Duration;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.Executor;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.locks.ReentrantLock;

/**
 * 管理端长任务的状态查询与 SSE 订阅入口。
 *
 * <p>
 * 任务创建由各业务 Controller 完成；这里统一校验任务权限、转发状态事件并管理 SSE 连接生命周期，不执行具体刷新业务。
 * </p>
 */
@RestController
@RequestMapping("/api/admin/tasks")
@Slf4j
public class AdminTaskController {

    @Resource
    private AdminTaskService adminTaskService;
    @Resource(name = "taskScheduler")
    private ThreadPoolTaskScheduler taskScheduler;
    /** 保活消息与进度事件共享写入上限。 */
    @Resource(name = "botStatusSseExecutor")
    private Executor progressWriter;

    /**
     * 返回读取。
     *
     * @param taskId 任务标识
     * @param ignored 框架回调要求传入的参数
     * @return 包含后台任务VO的响应
     */
    @PostMapping("/{taskId}")
    public ApiResponse<AdminTaskVO> get(@PathVariable UUID taskId, @RequestBody(required = false) EmptyDTO ignored) {
        AdminTaskDTO event = findAuthorized(taskId);
        return ApiResponse.ok(toVO(event));
    }

    /** 提交取消请求；实际任务退出前仍视为运行中。 */
    @PostMapping("/{taskId}/cancel")
    public ApiResponse<Void> cancel(@PathVariable UUID taskId) {
        findAuthorized(taskId);
        adminTaskService.cancel(taskId);
        return ApiResponse.ok();
    }

    /**
     * 返回{@code events}。
     *
     * @param taskId 任务标识
     * @return SSE{@code Emitter}
     */
    @GetMapping(value = "/{taskId}/events", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter events(@PathVariable UUID taskId) {
        findAuthorized(taskId);
        SseEmitter emitter = new SseEmitter(0L);
        log.info("管理端 SSE 建立, taskId={}", taskId);
        AtomicReference<TaskSubscription> subscription = new AtomicReference<>();
        AtomicReference<ScheduledFuture<?>> keepAlive = new AtomicReference<>();
        ReentrantLock sendLock = new ReentrantLock();
        AtomicBoolean closed = new AtomicBoolean();
        Runnable cleanup = () -> {
            if (closed.compareAndSet(false, true)) {
                log.info("管理端 SSE 关闭, taskId={}", taskId);
            }
            close(subscription, keepAlive);
        };
        emitter.onCompletion(cleanup);
        emitter.onTimeout(cleanup);
        emitter.onError(ignored -> cleanup.run());

        try {
            ScheduledFuture<?> keepAliveTask = taskScheduler
                .scheduleAtFixedRate(() -> sendKeepAlive(emitter, taskId, sendLock, cleanup), Duration.ofSeconds(25));
            keepAlive.set(keepAliveTask);
            if (closed.get())
                cleanup.run();

            // 终态由订阅回调先写入再关闭，避免二次查询抢先关闭连接。
            TaskSubscription registered = adminTaskService.subscribe(taskId, event -> {
                boolean sent = send(emitter, taskId, sendLock, SseEmitter.event().id(String.valueOf(event.sequence()))
                    .name(event.status().name().toLowerCase()).data(toVO(event)), cleanup, "事件发送失败");
                if (sent && isTerminal(event)) {
                    emitter.complete();
                }
            });
            subscription.set(registered);
            if (closed.get())
                cleanup.run();
        } catch (RuntimeException exception) {
            cleanup.run();
            emitter.completeWithError(exception);
        }
        return emitter;
    }

    /**
     * 向管理任务事件流发送保活数据。
     *
     * @param emitter {@code emitter}
     * @param taskId 任务标识
     * @param sendLock 发送锁
     * @param cleanup 清理
     */
    private void sendKeepAlive(SseEmitter emitter, UUID taskId, ReentrantLock sendLock, Runnable cleanup) {
        try {
            progressWriter.execute(() -> {
                if (sendLock.tryLock()) {
                    try {
                        send(emitter, taskId, sendLock, SseEmitter.event().name("keepalive").data("ping"), cleanup,
                            "保活发送失败");
                    } finally {
                        sendLock.unlock();
                    }
                }
            });
        } catch (RejectedExecutionException busy) {
            log.debug("SSE 写入繁忙，跳过本次保活, taskId={}", taskId);
        }
    }

    /**
     * 所有 SSE 写入共享同一连接异常边界，避免事件和保活各自复制清理逻辑。
     *
     * @return {@code true} 表示事件已写入，{@code false} 表示连接已清理
     */
    private static boolean send(SseEmitter emitter, UUID taskId, ReentrantLock sendLock, SseEventBuilder event,
        Runnable cleanup, String operation) {
        try {
            sendLock.lock();
            try {
                emitter.send(event);
            } finally {
                sendLock.unlock();
            }
            return true;
        } catch (IOException | RuntimeException exception) {
            disconnect(emitter, taskId, cleanup, operation, exception);
            return false;
        }
    }

    /**
     * 查找{@code Authorized}。
     *
     * @param taskId 任务标识
     * @return 后台任务
     */
    private AdminTaskDTO findAuthorized(UUID taskId) {
        AdminTaskDTO event =
            adminTaskService.find(taskId).orElseThrow(() -> new BusinessException(AdminTaskErrorCode.NOT_FOUND));
        StpUtil.checkPermission(adminTaskService.requiredPermission(taskId)
            .orElseThrow(() -> new BusinessException(AdminTaskErrorCode.NOT_FOUND)));
        return event;
    }

    /**
     * 判断终态是否成立。
     *
     * @param event 事件
     * @return 终态是否成立
     */
    private static boolean isTerminal(AdminTaskDTO event) {
        return event.status() == AdminTaskStatus.COMPLETED || event.status() == AdminTaskStatus.FAILED
            || event.status() == AdminTaskStatus.CANCELLED;
    }

    /**
     * 将当前数据转换为VO。
     *
     * @param event 事件
     * @return 后台任务
     */
    private static AdminTaskVO toVO(AdminTaskDTO event) {
        return new AdminTaskVO(event.taskId(), event.taskType(), event.status(), event.stage(), event.message(),
            event.current(), event.total(), event.percent(), event.result(), event.error(), event.errorCode(),
            event.errorType(), event.sequence(), event.updatedAt());
    }

    /**
     * 处理断开连接相关状态。
     *
     * @param emitter {@code emitter}
     * @param taskId 任务标识
     * @param cleanup 清理
     * @param operation 操作
     * @param exception 触发本次处理的异常或失败原因
     */
    private static void disconnect(SseEmitter emitter, UUID taskId, Runnable cleanup, String operation,
        Exception exception) {
        log.debug("管理端 SSE {}, taskId={}", operation, taskId, exception);
        cleanup.run();
        emitter.complete();
    }

    /**
     * 连接结束时同时取消保活任务和状态订阅。该方法必须幂等，因为完成、超时、 发送异常可能并发触发。
     */
    private static void close(AtomicReference<TaskSubscription> subscription,
        AtomicReference<ScheduledFuture<?>> keepAlive) {
        ScheduledFuture<?> keepAliveTask = keepAlive.getAndSet(null);
        if (keepAliveTask != null) {
            keepAliveTask.cancel(false);
        }
        TaskSubscription taskSubscription = subscription.getAndSet(null);
        if (taskSubscription != null) {
            taskSubscription.close();
        }
    }
}
