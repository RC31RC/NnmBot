package com.nnm.bot.qqsdk.gateway;

import java.util.Objects;
import java.util.concurrent.Executor;
import java.util.concurrent.ThreadPoolExecutor;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

/**
 * QQ Gateway 入站事件执行器。
 *
 * <p>
 * 协议回调只负责把事件交给这个执行器。执行器使用虚拟线程承载事件处理，并以有界队列和直接拒绝策略 保护 WebSocket 回调线程以及下游数据库和命令队列。
 * </p>
 */
public final class QqOfficialGatewayExecutor implements Executor, AutoCloseable {

    /** 执行监听器回调，队列满时立即拒绝提交。 */
    private final ThreadPoolTaskExecutor delegate;

    /**
     * 创建有限并发和等待队列的 QQ Gateway 入站执行器。
     *
     * @param threadNamePrefix 入站虚拟线程的名称前缀
     * @param concurrency 可同时处理的事件数
     * @param queueCapacity 等待处理的事件容量
     * @param awaitTerminationMillis 关闭时允许等待的时长，按秒向上取整
     * @throws IllegalArgumentException 并发、容量或等待时间不合法时
     */
    public QqOfficialGatewayExecutor(String threadNamePrefix, int concurrency, int queueCapacity,
        long awaitTerminationMillis) {
        if (concurrency < 1 || queueCapacity < 1 || awaitTerminationMillis < 0) {
            throw new IllegalArgumentException("QQ Gateway 入站执行器容量无效");
        }
        delegate = new ThreadPoolTaskExecutor();
        delegate.setCorePoolSize(concurrency);
        delegate.setMaxPoolSize(concurrency);
        delegate.setQueueCapacity(queueCapacity);
        delegate.setThreadNamePrefix(Objects.requireNonNull(threadNamePrefix));
        delegate.setVirtualThreads(true);
        delegate.setRejectedExecutionHandler(new ThreadPoolExecutor.AbortPolicy());
        delegate.setWaitForTasksToCompleteOnShutdown(true);
        delegate.setAwaitTerminationSeconds(
            Math.toIntExact(Math.min(Integer.MAX_VALUE, Math.max(0L, (awaitTerminationMillis + 999L) / 1000L))));
        delegate.initialize();
    }

    /**
     * 执行QQ 官方网关执行器。
     *
     * @param command 命令
     */
    @Override
    public void execute(Runnable command) {
        delegate.execute(command);
    }

    /** 关闭QQ 官方网关执行器并停止关联的执行器。 */
    @Override
    public void close() {
        delegate.shutdown();
    }
}
