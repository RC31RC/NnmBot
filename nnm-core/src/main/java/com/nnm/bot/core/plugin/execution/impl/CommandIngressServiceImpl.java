package com.nnm.bot.core.plugin.execution.impl;

import com.nnm.bot.core.group.cache.GroupMemberNameCache;
import cn.hutool.core.text.CharSequenceUtil;
import com.nnm.bot.common.http.HttpDiagnostics;
import com.nnm.bot.core.plugin.CommandLog;
import com.nnm.bot.core.plugin.constant.CommandExecutionConstants.IngressEvent;
import com.nnm.bot.core.plugin.constant.CommandExecutionConstants.IngressPhase;
import com.nnm.bot.core.messaging.cache.MessageReferenceCache;
import com.nnm.bot.core.group.service.BotGroupCommandContextResolver;

import com.nnm.bot.core.plugin.constant.CommandExecutionConstants.IngressState;

import com.nnm.bot.core.config.ExecutorProperties.CommandIngress;
import java.util.Map.Entry;
import com.nnm.bot.core.config.ExecutorProperties;
import com.nnm.bot.core.config.CommandRoutingProperties;
import com.nnm.bot.core.messaging.model.BotIncomingAttachment;
import com.nnm.bot.core.messaging.model.BotMessageContext;
import com.nnm.bot.core.plugin.execution.CommandDispatcher;
import com.nnm.bot.core.plugin.execution.CommandCall;
import com.nnm.bot.core.plugin.constant.CommandExecutionConstants.CommandIngressResult;
import com.nnm.bot.core.plugin.constant.CommandExecutionConstants.CommandErrorCode;
import com.nnm.bot.common.error.SystemException;
import com.nnm.bot.core.plugin.execution.CommandIngressService;
import com.nnm.bot.core.plugin.execution.CommandMatch;
import com.nnm.bot.core.plugin.registry.CommandRegistry;
import com.nnm.bot.core.plugin.response.ReplyDeliveryException;
import com.nnm.bot.core.metrics.BotMetrics;
import io.micrometer.core.instrument.MeterRegistry;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.Resource;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;
import java.util.concurrent.locks.Condition;
import java.util.concurrent.locks.ReentrantLock;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.SmartLifecycle;
import org.springframework.core.task.AsyncTaskExecutor;
import org.springframework.core.task.TaskRejectedException;
import org.springframework.stereotype.Service;
import com.nnm.bot.core.plugin.api.CommandInvocation;

/** 本机命令准入与有界派发；短状态锁内不执行匹配、背压等待或外部 I/O。 */
@Slf4j
@Service
public class CommandIngressServiceImpl implements CommandIngressService, SmartLifecycle {

    /** 队列轮询只用于响应停机，不承担业务等待超时。 */
    private static final long QUEUE_POLL_MILLIS = 100;
    /** 调用状态和集合节点的保守估算基数，单位字节。 */
    private static final long MESSAGE_OVERHEAD_BYTES = 512;
    /** 每个附件对象及索引的保守估算，单位字节。 */
    private static final long ATTACHMENT_OVERHEAD_BYTES = 128;
    /** 每个 UTF-16 字符对应的 UTF-8 最多预留字节。 */
    private static final int UTF8_BYTES_PER_CHARACTER = 3;

    /** 群内名片仅用于本机展示，不参与成员身份关联。 */
    @Resource
    private GroupMemberNameCache groupMemberNameCache;
    /** 非命令图片只登记有界摘要，供后续显式引用使用。 */
    @Resource
    private MessageReferenceCache messageReferenceCache;
    /** 决定命令队列容量、排队期限和在途消息字节预算。 */
    @Resource
    private ExecutorProperties executorProperties;
    /** 确保回执保留时间覆盖排队及跨渠道关联窗口。 */
    @Resource
    private CommandRoutingProperties commandRoutingProperties;
    /** 入站只读拓扑快照，避免未纳管群消息占用派发与引用缓存容量。 */
    @Resource
    private BotGroupCommandContextResolver botGroupCommandContextResolver;
    /** 提供当前可匹配命令与触发词的内存快照。 */
    @Resource
    private CommandRegistry commandRegistry;
    /** 在应用执行器中运行已经匹配的命令。 */
    @Resource
    private CommandDispatcher commandDispatcher;
    /** 承担命令业务与外部 I/O，只有派发线程可以等待执行容量。 */
    @Resource(name = "applicationTaskExecutor")
    private AsyncTaskExecutor applicationExecutor;
    /** 在启用监控时记录排队、派发、运行与在途字节数。 */
    @Resource
    private ObjectProvider<MeterRegistry> meterRegistryProvider;

    // 接纳、任务状态与关闭共用一把短锁；锁内不匹配、不提交执行器、不执行业务。
    private final ReentrantLock stateLock = new ReentrantLock();
    private final Condition drained = stateLock.newCondition();
    private final Set<PendingCommand> pending = new HashSet<>();
    private ArrayBlockingQueue<PendingCommand> queue;
    private MeterRegistry meters;
    private Thread dispatchThread;
    private boolean accepting;
    private boolean stopping;
    private int waiting;
    private int running;
    private int dispatching;
    private long reservedBytes;

    /** 启动时校验回执时长，建立有界队列并注册可用的监控指标。 */
    @PostConstruct
    public void initialize() {
        executorProperties.validate();
        if (commandRoutingProperties.receiptRetention().compareTo(executorProperties.getCommandIngress()
            .getMaxQueueWait().plus(commandRoutingProperties.correlationWindow())) < 0) {
            throw new IllegalArgumentException("回执保留时长必须覆盖命令排队与关联窗口");
        }
        queue = new ArrayBlockingQueue<>(executorProperties.getCommandIngress().getQueueCapacity());
        meters = meterRegistryProvider.getIfAvailable();
        if (meters != null) {
            meters.gauge("nnm.command.ingress.queued", this, value -> value.snapshot().queued());
            meters.gauge("nnm.command.ingress.dispatching", this, value -> value.snapshot().dispatching());
            meters.gauge("nnm.command.ingress.running", this, value -> value.snapshot().running());
            meters.gauge("nnm.command.ingress.pending.bytes", this, value -> value.snapshot().reservedBytes());
        }
    }

    /**
     * 返回接收。
     *
     * @param context 当前操作使用的机器人消息上下文
     * @param connectionValid 连接有效
     * @return 命令接入结果
     */
    @Override
    public CommandIngressResult accept(BotMessageContext context, BooleanSupplier connectionValid) {
        Objects.requireNonNull(context, "context must not be null");
        Objects.requireNonNull(connectionValid, "connectionValid must not be null");
        event(IngressEvent.RECEIVED);
        if (!botGroupCommandContextResolver.isSourceAllowed(context)) {
            event(IngressEvent.REJECTED_UNMANAGED_GROUP);
            log.debug("群消息未进入命令匹配 trace={} 渠道={} 机器人={} 原因={}", context.traceId(), context.platform(),
                context.botAccountId(), CommandIngressResult.REJECTED_UNMANAGED_GROUP.getDescription());
            return CommandIngressResult.REJECTED_UNMANAGED_GROUP;
        }
        long bytes = payloadBytes(context);
        if (bytes > executorProperties.getCommandIngress().getMaxMessageBytes()) {
            return rejected(CommandIngressResult.REJECTED_TOO_LARGE, context, null);
        }
        groupMemberNameCache.observe(context);
        messageReferenceCache.observe(context);
        // 纯附件可供后续引用，但没有触发词，无需匹配或记录未命中日志。
        if (CharSequenceUtil.isBlank(context.message())) {
            event(IngressEvent.UNMATCHED);
            return CommandIngressResult.NOT_MATCHED;
        }
        CommandMatch match = matchObserved(context);
        if (match == null) {
            event(IngressEvent.UNMATCHED);
            log.info("消息未匹配命令 trace={} 渠道={} 机器人={} 会话={} 原因=触发词或参数未匹配", context.traceId(), context.platform(),
                context.botAccountId(), context.scope());
            return CommandIngressResult.NOT_MATCHED;
        }
        String command = match.invocation().commandCode();
        log.info("消息已匹配命令 trace={} 渠道={} 机器人={} 会话={} 命令={}({}) 触发词={} 有参数={} 入参={}", context.traceId(),
            context.platform(), context.botAccountId(), context.scope(), match.command().descriptor().name(), command,
            HttpDiagnostics.safeFailureMessage(match.invocation().matchedAlias(), null),
            CharSequenceUtil.isNotBlank(match.invocation().arguments()), CommandLog.arguments(match.invocation()));
        CommandIngressResult commandIngressResult = withStateLock(() -> {
            if (!accepting)
                return CommandIngressResult.REJECTED_SHUTDOWN;
            CommandIngress limits = executorProperties.getCommandIngress();
            if (waiting >= limits.getQueueCapacity() || pending
                .size() >= executorProperties.getVirtual().getApplicationConcurrency() + limits.getQueueCapacity()
                || bytes > limits.getMaxPendingBytes() - reservedBytes) {
                return CommandIngressResult.REJECTED_CAPACITY;
            }
            PendingCommand task = new PendingCommand(match, connectionValid, bytes);
            if (!queue.offer(task)) {
                throw new SystemException(CommandErrorCode.INGRESS_STATE_INVALID, "命令队列与准入容量状态不一致");
            }
            pending.add(task);
            waiting++;
            reservedBytes += bytes;
            event(IngressEvent.ACCEPTED);
            return CommandIngressResult.ACCEPTED;
        });
        return commandIngressResult == CommandIngressResult.ACCEPTED ? commandIngressResult
            : rejected(commandIngressResult, context, match);
    }

    /** 启动命令接入。 */
    @Override
    public void start() {
        withStateLock(() -> {
            if (accepting)
                return;
            if (dispatchThread != null && dispatchThread.isAlive()) {
                throw new SystemException(CommandErrorCode.INGRESS_STATE_INVALID, "上一个命令派发器尚未停止");
            }
            stopping = false;
            accepting = true;
            // 独立生命周期线程可以等待应用容量，绝不占用它所提交的应用执行额度。
            dispatchThread = Thread.ofPlatform().daemon().name("nnm-command-ingress").start(this::drain);
        });
    }

    /** 处理{@code drain}相关状态。 */
    private void drain() {
        try {
            while (!Thread.currentThread().isInterrupted()) {
                if (withStateLock(() -> stopping && waiting == 0))
                    return;
                PendingCommand task = queue.poll(QUEUE_POLL_MILLIS, TimeUnit.MILLISECONDS);
                if (task == null)
                    continue;
                if (!markDispatching(task))
                    continue;
                try {
                    applicationExecutor.execute(() -> execute(task));
                } catch (TaskRejectedException failure) {
                    if (finish(task, IngressEvent.SUBMISSION_REJECTED)) {
                        log.warn("命令未执行 trace={} 命令={} 原因=执行器拒绝接纳", task.match.invocation().context().traceId(),
                            task.match.invocation().commandCode());
                    }
                    if (!isStopping())
                        throw failure;
                }
            }
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
        } catch (RuntimeException failure) {
            log.error("命令派发线程异常退出", failure);
            throw failure;
        } finally {
            List<PendingCommand> cancelled = withStateLock(() -> {
                accepting = false;
                stopping = true;
                List<PendingCommand> tasks = cancelWaiting();
                drained.signalAll();
                return tasks;
            });
            logCancelled(cancelled);
        }
    }

    /**
     * 执行命令接入。
     *
     * @param task 任务
     */
    private void execute(PendingCommand task) {
        long started = System.nanoTime();
        if (!markRunning(task, started))
            return;
        CommandInvocation invocation = task.match.invocation();
        String trace = invocation.context().traceId();
        timing(IngressPhase.WAIT, started - task.submitted);
        BotMetrics.duration(meters, "ingressWait", started - task.submitted);
        IngressEvent outcome = IngressEvent.FAILED;
        try {
            if (!task.connectionValid.getAsBoolean()) {
                outcome = IngressEvent.CONNECTION_INVALID;
                log.warn("命令未执行 trace={} 命令={} 原因=入站连接已失效", trace, invocation.commandCode());
                return;
            }
            log.info("命令开始执行 trace={} 命令={} 排队耗时ms={}", trace, invocation.commandCode(),
                TimeUnit.NANOSECONDS.toMillis(started - task.submitted));
            commandDispatcher.dispatch(CommandCall.text(task.match));
            outcome = IngressEvent.COMPLETED;
        } catch (ReplyDeliveryException failure) {
            // 回复层已记录失败阶段。此处是异步任务终点，保留失败指标和可选堆栈。
            log.debug("命令投递失败堆栈 trace={} 命令={}", trace, invocation.commandCode(), failure);
        } catch (RuntimeException failure) {
            // 线程池可能将任务异常留在 Future 中；入口负责记录，不能在这里补发机器人回复。
            log.error("命令执行任务失败 trace={} 命令={}", trace, invocation.commandCode(), failure);
            throw failure;
        } finally {
            long elapsed = System.nanoTime() - started;
            // 容量归还不依赖指标记录成功；执行异常直接向任务边界传播。
            finish(task, IngressEvent.TERMINATED);
            timing(IngressPhase.EXECUTION, elapsed);
            BotMetrics.duration(meters, "command", elapsed);
            event(outcome);
        }
    }

    /** 在短锁内结束一次任务；持锁调用方使用 finishLocked 避免隐藏重入。 */
    private boolean finish(PendingCommand task, IngressEvent outcome) {
        return withStateLock(() -> finishLocked(task, outcome));
    }

    /** 调用方必须持有 stateLock，状态与容量一并归还。 */
    private boolean finishLocked(PendingCommand task, IngressEvent outcome) {
        if (task.state == IngressState.TERMINATED)
            return false;
        if (task.state == IngressState.RUNNING)
            running--;
        else
            waiting--;
        if (task.state == IngressState.DISPATCHING)
            dispatching--;
        task.state = IngressState.TERMINATED;
        pending.remove(task);
        reservedBytes -= task.bytes;
        event(outcome);
        drained.signalAll();
        return true;
    }

    /** 从队列取出只标记派发，不在持锁时提交可能背压的执行器。 */
    private boolean markDispatching(PendingCommand task) {
        return withStateLock(() -> {
            if (task.state != IngressState.QUEUED)
                return false;
            task.state = IngressState.DISPATCHING;
            dispatching++;
            return true;
        });
    }

    /** 排队已超时则直接归还容量，只有有效派发可以转为运行。 */
    private boolean markRunning(PendingCommand task, long started) {
        IngressEvent rejection = withStateLock(() -> {
            if (task.state != IngressState.DISPATCHING)
                return IngressEvent.CANCELLED;
            if (started - task.submitted >= executorProperties.getCommandIngress().getMaxQueueWait().toNanos()) {
                finishLocked(task, IngressEvent.EXPIRED);
                return IngressEvent.EXPIRED;
            }
            task.state = IngressState.RUNNING;
            waiting--;
            dispatching--;
            running++;
            return null;
        });
        if (rejection == IngressEvent.EXPIRED)
            log.warn("命令未执行 trace={} 命令={} 原因=排队超时 排队耗时ms={}", task.match.invocation().context().traceId(),
                task.match.invocation().commandCode(), TimeUnit.NANOSECONDS.toMillis(started - task.submitted));
        return rejection == null;
    }

    /** 停止命令接入。 */
    @Override
    public void stop() {
        long deadline = System.nanoTime() + executorProperties.getAwaitTermination().toNanos();
        List<PendingCommand> cancelled = new ArrayList<>();
        try {
            withStateLock(() -> stopAndAwaitLocked(deadline, cancelled));
        } finally {
            logCancelled(cancelled);
        }
    }

    /** Condition 暂时释放状态锁；唤醒后重新检查，线程中断时仍完成等待任务清理。 */
    private void stopAndAwaitLocked(long deadline, List<PendingCommand> cancelled) {
        accepting = false;
        stopping = true;
        Thread worker = dispatchThread;
        try {
            long remaining;
            while (!pending.isEmpty() && (remaining = deadline - System.nanoTime()) > 0) {
                drained.awaitNanos(remaining);
            }
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            throw new SystemException(CommandErrorCode.INGRESS_INTERRUPTED, "等待命令任务结束时被中断", interrupted);
        } finally {
            cancelled.addAll(cancelWaiting());
            if (worker != null)
                worker.interrupt();
        }
    }

    /**
     * 取消{@code Waiting}。
     *
     * @return 匹配到的待处理命令列表
     */
    private List<PendingCommand> cancelWaiting() {
        queue.clear();
        List<PendingCommand> cancelled = pending.stream().filter(task -> task.state != IngressState.RUNNING).toList();
        cancelled.forEach(task -> finishLocked(task, IngressEvent.CANCELLED));
        return cancelled;
    }

    /**
     * 记录已取消。
     *
     * @param cancelled 已取消
     */
    private void logCancelled(List<PendingCommand> cancelled) {
        for (PendingCommand task : cancelled)
            log.info("命令未执行 trace={} 命令={} 原因=服务停止时取消排队", task.match.invocation().context().traceId(),
                task.match.invocation().commandCode());
    }

    /**
     * 判断{@code Stopping}是否成立。
     *
     * @return {@code Stopping}是否成立
     */
    private boolean isStopping() {
        return withStateLock(() -> stopping);
    }

    /**
     * 判断运行中是否成立。
     *
     * @return 运行中是否成立
     */
    @Override
    public boolean isRunning() {
        return withStateLock(() -> accepting);
    }

    /**
     * 返回快照。
     *
     * @return 快照
     */
    public Snapshot snapshot() {
        return withStateLock(
            () -> new Snapshot(waiting - dispatching, dispatching, running, pending.size(), reservedBytes));
    }

    /** 仅在匹配观测边界记录失败，不让基础设施捕获散落在接纳逻辑中。 */
    private CommandMatch matchObserved(BotMessageContext botMessageContext) {
        try {
            return commandRegistry.match(botMessageContext).orElse(null);
        } catch (RuntimeException failure) {
            event(IngressEvent.MATCH_FAILED);
            log.error("命令匹配失败 trace={} 渠道={} 机器人={}", botMessageContext.traceId(), botMessageContext.platform(),
                botMessageContext.botAccountId(), failure);
            throw failure;
        }
    }

    /** 短状态读取或迁移的唯一锁边界。 */
    private <T> T withStateLock(Supplier<T> action) {
        stateLock.lock();
        try {
            return action.get();
        } finally {
            stateLock.unlock();
        }
    }

    /** 无返回值的状态迁移沿用同一个锁边界。 */
    private void withStateLock(Runnable action) {
        withStateLock(() -> {
            action.run();
            return null;
        });
    }

    /**
     * 返回已拒绝。
     *
     * @param result 当前操作使用的命令接入结果
     * @param context 当前操作使用的机器人消息上下文
     * @param match 匹配结果
     * @return 命令接入结果
     */
    private CommandIngressResult rejected(CommandIngressResult result, BotMessageContext context, CommandMatch match) {
        IngressEvent outcome = switch (result) {
            case REJECTED_CAPACITY -> IngressEvent.REJECTED_CAPACITY;
            case REJECTED_SHUTDOWN -> IngressEvent.REJECTED_SHUTDOWN;
            case REJECTED_TOO_LARGE -> IngressEvent.REJECTED_TOO_LARGE;
            default -> throw new SystemException(CommandErrorCode.INGRESS_STATE_INVALID, "非拒绝状态不能登记为入口拒绝: " + result);
        };
        event(outcome);
        if (result == CommandIngressResult.REJECTED_TOO_LARGE) {
            log.warn("消息未进入命令队列 trace={} 渠道={} 机器人={} 原因={} 估算字节={} 单条上限={} 附件数={}", context.traceId(),
                context.platform(), context.botAccountId(), result.getDescription(), payloadBytes(context),
                executorProperties.getCommandIngress().getMaxMessageBytes(), context.attachments().size());
            return result;
        }
        log.warn("消息未进入命令队列 trace={} 渠道={} 机器人={} 命令={} 原因={}", context.traceId(), context.platform(),
            context.botAccountId(), match == null ? "-" : match.invocation().commandCode(), result.getDescription());
        return result;
    }

    /**
     * 提供本次操作需要发布的事件数据。
     *
     * @param outcome 结果
     */
    private void event(IngressEvent outcome) {
        if (meters != null)
            meters.counter("nnm.command.ingress.events", "outcome", outcome.tag()).increment();
    }

    /**
     * 处理时间信息相关状态。
     *
     * @param phase {@code phase}
     * @param nanos 纳秒
     */
    private void timing(IngressPhase phase, long nanos) {
        if (meters != null)
            meters.timer("nnm.command.ingress.duration", "phase", phase.tag()).record(Duration.ofNanos(nanos));
    }

    /**
     * 计算或读取载荷字节。
     *
     * @param context 当前操作使用的机器人消息上下文
     * @return 载荷字节
     */
    private long payloadBytes(BotMessageContext context) {
        // UTF-16 每字符最多预留 3 个 UTF-8 字节；原生来源仅保留发送定位信息。
        long characters = length(context.rawMessage()) * 2 + length(context.message()) + length(context.botAccountId())
            + length(context.senderId()) + length(context.conversationId()) + length(context.messageId());
        for (BotIncomingAttachment attachment : context.attachments()) {
            characters += length(attachment.fileName()) + length(attachment.contentType()) + length(attachment.url())
                + length(attachment.fileId());
            for (Entry<String, String> entry : attachment.metadata().entrySet()) {
                characters += length(entry.getKey()) + length(entry.getValue());
            }
        }
        if (context.reference() != null) {
            characters += length(context.reference().id());
            for (BotIncomingAttachment attachment : context.reference().attachments()) {
                characters += attachment.toString().length();
            }
        }
        return MESSAGE_OVERHEAD_BYTES + characters * UTF8_BYTES_PER_CHARACTER
            + context.attachments().size() * ATTACHMENT_OVERHEAD_BYTES;
    }

    /**
     * 计算或读取长度。
     *
     * @param value 本次操作接收的值
     * @return 长度
     */
    private static long length(String value) {
        return value == null ? 0 : value.length();
    }

    public record Snapshot(int queued, int dispatching, int running, int inFlight, long reservedBytes) {
    }

    private static final class PendingCommand {
        private final CommandMatch match;
        private final BooleanSupplier connectionValid;
        private final long bytes;
        private final long submitted = System.nanoTime();
        private IngressState state = IngressState.QUEUED;

        /**
         * 初始化命令接入待处理命令持有的状态与依赖。
         *
         * @param match 匹配结果
         * @param connectionValid 连接有效
         * @param bytes 字节
         */
        private PendingCommand(CommandMatch match, BooleanSupplier connectionValid, long bytes) {
            this.match = match;
            this.connectionValid = connectionValid;
            this.bytes = bytes;
        }
    }
}
