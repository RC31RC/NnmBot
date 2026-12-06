package com.nnm.bot.core.config;

import com.nnm.bot.common.concurrent.BoundedTaskExecutor;
import com.nnm.bot.core.config.ExecutorProperties.Task;
import com.nnm.bot.core.qqofficial.config.QqMediaUploadProperties;
import com.nnm.bot.qqsdk.api.QqOfficialMediaPartExecutor;
import com.nnm.bot.qqsdk.gateway.QqOfficialGatewayExecutor;
import com.nnm.bot.qqsdk.config.QqOfficialGatewayProperties;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.task.AsyncTaskExecutor;
import org.springframework.core.task.SimpleAsyncTaskExecutor;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler;

import com.nnm.bot.core.jmcomic.config.JmComicProperties;
import java.util.concurrent.ThreadPoolExecutor;
import com.nnm.bot.qqsdk.config.QqOfficialGatewayProperties.Inbound;

/** 装配有界平台线程池、背压虚拟线程执行器及计算任务门面。 */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties({ExecutorProperties.class, QqMediaUploadProperties.class,
    QqOfficialGatewayProperties.class})
public class ExecutorConfig {

    /**
     * 为同一 JVM 的 QQ 实例共享分片网络工作线程，超出容量时立即拒绝。
     *
     * @param properties 分片并发与排队预算
     * @return 由 Spring 管理生命周期的分片执行器
     */
    @Bean
    public QqOfficialMediaPartExecutor qqMediaPartExecutor(QqMediaUploadProperties properties) {
        return new QqOfficialMediaPartExecutor(properties.partWorkers(), properties.partQueueCapacity());
    }

    /** 整包章节下载独立限流；排队任务数受作品并发数和章节线程数约束。 */
    @Bean
    public ThreadPoolTaskExecutor jmDownloadExecutor(JmComicProperties properties) {
        ThreadPoolTaskExecutor threadPoolTaskExecutor = new ThreadPoolTaskExecutor();
        threadPoolTaskExecutor.setCorePoolSize(properties.getDownloadThreads());
        threadPoolTaskExecutor.setMaxPoolSize(properties.getDownloadThreads());
        threadPoolTaskExecutor.setQueueCapacity(properties.getMaxConcurrentTasks() * properties.getDownloadThreads());
        threadPoolTaskExecutor.setThreadNamePrefix("nnm-jm-download-");
        threadPoolTaskExecutor.setWaitForTasksToCompleteOnShutdown(true);
        threadPoolTaskExecutor.setAwaitTerminationSeconds(30);
        return threadPoolTaskExecutor;
    }

    /**
     * CPU 密集型任务使用有界平台线程池，避免无限创建线程争抢 CPU。
     */
    @Bean(name = "cpuTaskExecutor")
    public ThreadPoolTaskExecutor cpuTaskExecutor(ExecutorProperties properties) {
        properties.validate();
        Task task = properties.getPlatform().getTask();

        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(task.getCoreSize());
        executor.setMaxPoolSize(task.getMaxSize());
        executor.setQueueCapacity(task.getQueueCapacity());
        executor.setKeepAliveSeconds(Math.toIntExact(task.getKeepAlive().toSeconds()));
        executor.setAllowCoreThreadTimeOut(true);
        executor.setThreadNamePrefix("nnm-task-");
        executor.setRejectedExecutionHandler(new ThreadPoolExecutor.AbortPolicy());
        executor.setWaitForTasksToCompleteOnShutdown(true);
        executor.setAwaitTerminationSeconds(Math.toIntExact(properties.getAwaitTermination().toSeconds()));
        return executor;
    }

    /** 创建由 CPU 池和队列容量共同限流的图片计算执行器。 */
    @Bean(destroyMethod = "close")
    public BoundedTaskExecutor imageTaskExecutor(ExecutorProperties properties,
        @Qualifier("cpuTaskExecutor") AsyncTaskExecutor cpuExecutor) {
        properties.validate();
        return computationExecutor(cpuExecutor, properties,
            properties.getPlatform().getTask().getMaxSize() + properties.getPlatform().getTask().getQueueCapacity());
    }

    /**
     * 创建限制 OCR 在途量和结果等待时间的计算执行器。
     *
     * @param properties 执行器资源预算
     * @param cpuExecutor 有界 CPU 工作线程池
     * @return OCR 专用有界执行器
     */
    @Bean(destroyMethod = "close")
    public BoundedTaskExecutor ocrTaskExecutor(ExecutorProperties properties,
        @Qualifier("cpuTaskExecutor") AsyncTaskExecutor cpuExecutor) {
        properties.validate();
        return computationExecutor(cpuExecutor, properties, properties.getComputation().getOcrInFlight());
    }

    /**
     * 返回计算任务执行器。
     *
     * @param cpuExecutor {@code cpu}执行器
     * @param executorProperties 执行器配置项
     * @param maxInFlight 最大在集合中{@code Flight}
     * @return 有界任务执行器
     */
    private BoundedTaskExecutor computationExecutor(AsyncTaskExecutor cpuExecutor,
        ExecutorProperties executorProperties, int maxInFlight) {
        return new BoundedTaskExecutor(cpuExecutor, maxInFlight, executorProperties.getComputation().getMaxQueueWait(),
            executorProperties.getComputation().getResultTimeout());
    }

    /**
     * WebSocket、外部 I/O 和管理长任务使用虚拟线程。
     *
     * <p>
     * 虚拟线程本身创建成本低，但外部服务仍然需要限流，因此通过 {@code application-concurrency} 为执行器设置并发上限。达到上限时调用方 会阻塞等待许可，而不会无限制地向外部服务发起请求。
     * </p>
     */
    @Bean(name = {"applicationTaskExecutor", "taskExecutor"}, destroyMethod = "close")
    public AsyncTaskExecutor applicationTaskExecutor(ExecutorProperties properties) {
        properties.validate();
        return virtualExecutor("nnm-io-", properties.getVirtual().getApplicationConcurrency(), properties);
    }

    /**
     * 为每轮世界状态补充提供一个独立虚拟线程。另一分区由刷新线程处理。
     *
     * @param properties 应用的执行器关闭预算
     * @return 不排队的分区补充执行器
     */
    @Bean(destroyMethod = "close")
    public AsyncTaskExecutor worldStateSupplementExecutor(ExecutorProperties properties) {
        properties.validate();
        SimpleAsyncTaskExecutor simpleAsyncTaskExecutor = virtualExecutor("nnm-world-supplement-", 1, properties);
        simpleAsyncTaskExecutor.setRejectTasksWhenLimitReached(true);
        return simpleAsyncTaskExecutor;
    }

    /** 创建容量受配置约束的本地定时任务执行器。 */
    @Bean(name = {"taskScheduler", "scheduledExecutor"})
    public ThreadPoolTaskScheduler scheduledExecutor(ExecutorProperties properties) {
        properties.validate();

        ThreadPoolTaskScheduler threadPoolTaskScheduler = new ThreadPoolTaskScheduler();
        threadPoolTaskScheduler.setPoolSize(properties.getPlatform().getScheduler().getPoolSize());
        threadPoolTaskScheduler.setThreadNamePrefix("nnm-scheduler-");
        threadPoolTaskScheduler.setWaitForTasksToCompleteOnShutdown(true);
        threadPoolTaskScheduler
            .setAwaitTerminationSeconds(Math.toIntExact(properties.getAwaitTermination().toSeconds()));
        threadPoolTaskScheduler.setRemoveOnCancelPolicy(true);
        return threadPoolTaskScheduler;
    }

    /** 满载时由各渠道的重连策略重试，防止建连提交占住公共调度线程。 */
    @Bean(name = "webSocketConnectExecutor", destroyMethod = "close")
    public AsyncTaskExecutor webSocketConnectExecutor(ExecutorProperties properties) {
        properties.validate();
        SimpleAsyncTaskExecutor executor =
            virtualExecutor("nnm-connect-", properties.getVirtual().getConnectionConcurrency(), properties);
        executor.setRejectTasksWhenLimitReached(true);
        return executor;
    }

    /** QQ Gateway 入站事件统一经过此执行器，满载明确拒绝，禁止协议回调线程补跑。 */
    @Bean(name = "qqOfficialInboundExecutor", destroyMethod = "close")
    public QqOfficialGatewayExecutor qqOfficialInboundExecutor(ExecutorProperties properties,
        QqOfficialGatewayProperties gatewayProperties) {
        properties.validate();
        Inbound inbound = gatewayProperties.inbound();
        return new QqOfficialGatewayExecutor("nnm-qq-inbound-", inbound.concurrency(), inbound.queueCapacity(),
            properties.getAwaitTermination().toMillis());
    }

    /** 各页面 SSE 写入独立执行；达到并发预算时断开超额连接并由浏览器重试。 */
    @Bean(destroyMethod = "close")
    public AsyncTaskExecutor botStatusSseExecutor(ExecutorProperties properties) {
        properties.validate();
        SimpleAsyncTaskExecutor executor =
            virtualExecutor("nnm-bot-status-sse-", properties.getVirtual().getStatusSseConcurrency(), properties);
        executor.setRejectTasksWhenLimitReached(true);
        return executor;
    }

    /**
     * 返回{@code virtual}执行器。
     *
     * @param prefix 前缀
     * @param concurrency 并发度
     * @param properties 配置项
     * @return {@code SimpleAsync}任务执行器
     */
    private SimpleAsyncTaskExecutor virtualExecutor(String prefix, int concurrency, ExecutorProperties properties) {
        SimpleAsyncTaskExecutor executor = new SimpleAsyncTaskExecutor(prefix);
        executor.setVirtualThreads(true);
        // 在创建虚拟线程前背压，避免已排队的请求各自占用线程和业务对象。
        executor.setConcurrencyLimit(concurrency);
        executor.setCancelRemainingTasksOnClose(true);
        executor.setTaskTerminationTimeout(properties.getAwaitTermination().toMillis());
        return executor;
    }
}
