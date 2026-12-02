package com.nnm.bot.qqsdk.api;

import java.util.concurrent.ThreadPoolExecutor;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

/** SDK 的有界分片工作池。每个进程可在多个 QQ 账号之间共享一个实例。 */
public final class QqOfficialMediaPartExecutor extends ThreadPoolTaskExecutor {
    /**
     * 配置由 Spring 初始化和关闭的平台线程工作池。容量耗尽时立即拒绝，上传器等待已提交的分片退出。
     *
     * @param concurrency 同时执行的分片数
     * @param queueCapacity 待执行的分片数
     * @throws IllegalArgumentException 工作线程数小于 1 或排队容量小于工作线程数时
     */
    public QqOfficialMediaPartExecutor(int concurrency, int queueCapacity) {
        if (concurrency < 1 || queueCapacity < concurrency)
            throw new IllegalArgumentException("QQ 分片线程数和队列容量无效");
        setCorePoolSize(concurrency);
        setMaxPoolSize(concurrency);
        setQueueCapacity(queueCapacity);
        setThreadNamePrefix("nnm-qq-media-");
        setRejectedExecutionHandler(new ThreadPoolExecutor.AbortPolicy());
        setWaitForTasksToCompleteOnShutdown(true);
        setAwaitTerminationSeconds(30);
    }
}
