package com.nnm.bot.core.config;

import com.nnm.bot.common.concurrent.BoundedTaskExecutor;
import com.nnm.bot.core.config.ExecutorProperties.Task;
import com.nnm.bot.core.jmcomic.config.JmComicProperties;
import com.nnm.bot.core.qqofficial.config.QqMediaUploadProperties;
import com.nnm.bot.core.render.config.RenderProperties;
import com.nnm.bot.qqsdk.api.QqOfficialMediaPartExecutor;
import com.nnm.bot.qqsdk.config.QqOfficialGatewayProperties.Inbound;
import com.nnm.bot.qqsdk.config.QqOfficialGatewayProperties;
import com.nnm.bot.qqsdk.gateway.QqOfficialGatewayExecutor;
import java.util.concurrent.ThreadPoolExecutor;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import org.springframework.core.task.AsyncTaskExecutor;
import org.springframework.core.task.SimpleAsyncTaskExecutor;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler;

/** 装配有界平台线程池、背压虚拟线程执行器及计算任务门面。 */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties({ExecutorProperties.class, QqMediaUploadProperties.class,
    QqOfficialGatewayProperties.class})
public class ExecutorConfig {

    /**
     * 为同一 JVM 的 QQ 实例共享分片网络工作线程，超出容量时立即拒绝。
     *
     * @param qqMediaUploadProperties 分片并发与排队预算
     * @return 由 Spring 管理生命周期的分片执行器
     */
    @Bean
    public QqOfficialMediaPartExecutor qqMediaPartExecutor(QqMediaUploadProperties qqMediaUploadProperties) {
        return new QqOfficialMediaPartExecutor(qqMediaUploadProperties.partWorkers(),
            qqMediaUploadProperties.partQueueCapacity());
    }

    /** 整包章节下载独立限流；排队任务数受作品并发数和章节线程数约束。 */
    @Bean
    public ThreadPoolTaskExecutor jmDownloadExecutor(JmComicProperties jmComicProperties) {
        ThreadPoolTaskExecutor threadPoolTaskExecutor = new ThreadPoolTaskExecutor();
        threadPoolTaskExecutor.setCorePoolSize(jmComicProperties.getDownloadThreads());
        threadPoolTaskExecutor.setMaxPoolSize(jmComicProperties.getDownloadThreads());
        threadPoolTaskExecutor
            .setQueueCapacity(jmComicProperties.getMaxConcurrentTasks() * jmComicProperties.getDownloadThreads());
        threadPoolTaskExecutor.setThreadNamePrefix("nnm-jm-download-");
        threadPoolTaskExecutor.setWaitForTasksToCompleteOnShutdown(true);
        threadPoolTaskExecutor.setAwaitTerminationSeconds(30);
        return threadPoolTaskExecutor;
    }

    /**
     * CPU 密集型任务使用有界平台线程池，避免无限创建线程争抢 CPU。
     */
    @Bean(name = "cpuTaskExecutor")
    public ThreadPoolTaskExecutor cpuTaskExecutor(ExecutorProperties executorProperties,
        RenderProperties renderProperties) {
        executorProperties.validate();
        Task task = executorProperties.getPlatform().getTask();

        // 热线程数和并发上限均受浏览器预算约束。业务在途上限仍由门面统一控制。
        int workers = task.renderWorkers(renderProperties);
        // 热池会先入队再唤醒空闲线程，物理队列需能短暂容纳全部已获许可的任务。
        return fixedBudget(executorProperties, "nnm-render-", Math.min(task.getCoreSize(), workers), workers,
            task.imageCapacity());
    }

    /** OCR 的在途门面已限制并发，工作池独立于渲染。 */
    @Bean
    public ThreadPoolTaskExecutor ocrWorkerExecutor(ExecutorProperties executorProperties) {
        int workers = executorProperties.getComputation().getOcrInFlight();
        return fixedBudget(executorProperties, "nnm-ocr-", workers, workers, workers);
    }

    /** 管理长任务使用独立队列，满载立即拒绝，让提交方及时释放业务锁。 */
    @Bean
    public ThreadPoolTaskExecutor adminTaskExecutor(ExecutorProperties executorProperties) {
        int workers = executorProperties.getPlatform().getAdminWorkers();
        return fixedBudget(executorProperties, "nnm-admin-", workers, workers,
            executorProperties.getPlatform().getAdminQueueCapacity());
    }

    /** 为不同工作负载分别创建有界队列和工作线程，空闲时回收线程。 */
    private ThreadPoolTaskExecutor fixedBudget(ExecutorProperties executorProperties, String prefix, int coreSize,
        int maxSize, int queueCapacity) {
        executorProperties.validate();
        Task task = executorProperties.getPlatform().getTask();
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(coreSize);
        executor.setMaxPoolSize(maxSize);
        executor.setQueueCapacity(queueCapacity);
        executor.setKeepAliveSeconds(Math.toIntExact(task.getKeepAlive().toSeconds()));
        executor.setAllowCoreThreadTimeOut(task.getKeepAlive().toSeconds() > 0);
        executor.setThreadNamePrefix(prefix);
        executor.setRejectedExecutionHandler(new ThreadPoolExecutor.AbortPolicy());
        executor.setWaitForTasksToCompleteOnShutdown(true);
        executor.setAwaitTerminationSeconds(Math.toIntExact(executorProperties.getAwaitTermination().toSeconds()));
        return executor;
    }

    /** 创建由 CPU 池和队列容量共同限流的图片计算执行器。 */
    @Bean(destroyMethod = "close")
    public BoundedTaskExecutor imageTaskExecutor(ExecutorProperties executorProperties,
        @Qualifier("cpuTaskExecutor") AsyncTaskExecutor cpuExecutor) {
        executorProperties.validate();
        return computationExecutor(cpuExecutor, executorProperties,
            executorProperties.getPlatform().getTask().imageCapacity());
    }

    /**
     * 创建限制 OCR 在途量和结果等待时间的计算执行器。
     *
     * @param executorProperties 执行器资源预算
     * @param cpuExecutor 有界 CPU 工作线程池
     * @return OCR 专用有界执行器
     */
    @Bean(destroyMethod = "close")
    public BoundedTaskExecutor ocrTaskExecutor(ExecutorProperties executorProperties,
        @Qualifier("ocrWorkerExecutor") AsyncTaskExecutor cpuExecutor) {
        executorProperties.validate();
        return computationExecutor(cpuExecutor, executorProperties,
            executorProperties.getComputation().getOcrInFlight());
    }

    /**
     * 返回计算任务执行器。
     *
     * @param asyncTaskExecutor {@code cpu}执行器
     * @param executorProperties 执行器配置项
     * @param maxInFlight 最大在集合中{@code Flight}
     * @return 有界任务执行器
     */
    private BoundedTaskExecutor computationExecutor(AsyncTaskExecutor asyncTaskExecutor,
        ExecutorProperties executorProperties, int maxInFlight) {
        return new BoundedTaskExecutor(asyncTaskExecutor, maxInFlight,
            executorProperties.getComputation().getMaxQueueWait(),
            executorProperties.getComputation().getResultTimeout());
    }

    /**
     * 命令和外部 I/O使用虚拟线程。
     *
     * <p>
     * 虚拟线程本身创建成本低，但外部服务仍然需要限流，因此通过 {@code application-concurrency} 为执行器设置并发上限。达到上限时调用方 会阻塞等待许可，而不会无限制地向外部服务发起请求。
     * </p>
     */
    @Bean(name = {"applicationTaskExecutor", "taskExecutor"}, destroyMethod = "close")
    public AsyncTaskExecutor applicationTaskExecutor(ExecutorProperties executorProperties) {
        executorProperties.validate();
        return virtualExecutor("nnm-io-", executorProperties.getVirtual().getApplicationConcurrency(),
            executorProperties);
    }

    /** 保持本机快照通知顺序，有限等待队列避免滞留任意数量的历史世界快照。 */
    @Bean
    public ThreadPoolTaskExecutor watchEventExecutor(ExecutorProperties executorProperties) {
        return fixedBudget(executorProperties, "nnm-watch-event-", 1, 1, 8);
    }

    /** 只允许不同群并发发送，同批结束才进入下一轮。 */
    @Bean(destroyMethod = "close")
    public AsyncTaskExecutor watchDeliveryExecutor(ExecutorProperties executorProperties) {
        return virtualExecutor("nnm-watch-send-", executorProperties.getVirtual().getWatchDeliveryConcurrency(),
            executorProperties);
    }

    /** 签到插画的目录与下载仅占用独立的两条虚拟线程，单批内不排队。 */
    @Bean(destroyMethod = "close")
    public AsyncTaskExecutor signInArtworkExecutor(ExecutorProperties executorProperties) {
        SimpleAsyncTaskExecutor executor = virtualExecutor("nnm-artwork-", 2, executorProperties);
        executor.setRejectTasksWhenLimitReached(true);
        return executor;
    }

    /** 每实例最多并发两个紫卡段位补查。满载时保留首查结果，不阻塞命令线程等待执行槽。 */
    @Bean(destroyMethod = "close")
    public AsyncTaskExecutor rivenSearchWindowExecutor(ExecutorProperties executorProperties) {
        executorProperties.validate();
        SimpleAsyncTaskExecutor executor = virtualExecutor("nnm-riven-window-", 2, executorProperties);
        executor.setRejectTasksWhenLimitReached(true);
        return executor;
    }

    /**
     * 集团赏金、营地、熔城、入侵分开执行，共用绝对截止时间。
     *
     * @param executorProperties 应用的执行器关闭预算
     * @return 不排队的分区补充执行器
     */
    @Bean(destroyMethod = "close")
    public AsyncTaskExecutor worldStateSupplementExecutor(ExecutorProperties executorProperties) {
        executorProperties.validate();
        SimpleAsyncTaskExecutor simpleAsyncTaskExecutor =
            virtualExecutor("nnm-world-supplement-", 4, executorProperties);
        simpleAsyncTaskExecutor.setRejectTasksWhenLimitReached(true);
        return simpleAsyncTaskExecutor;
    }

    /** 静态数据集已有单次重建保护，独立执行避免在提交时等待命令额度。 */
    @Bean(destroyMethod = "close")
    public AsyncTaskExecutor snapshotRebuildExecutor(ExecutorProperties executorProperties) {
        SimpleAsyncTaskExecutor executor = virtualExecutor("nnm-snapshot-",
            executorProperties.getVirtual().getSnapshotConcurrency(), executorProperties);
        executor.setRejectTasksWhenLimitReached(true);
        return executor;
    }

    /** 默认调度器处理本地短周期刷新和进度轮询。 */
    @Primary
    @Bean
    public ThreadPoolTaskScheduler taskScheduler(ExecutorProperties executorProperties) {
        return scheduler(executorProperties, "nnm-scheduler-",
            executorProperties.getPlatform().getScheduler().getPoolSize());
    }

    /** 每个 JVM 独立串行采集监控数据，缓存库延迟不阻塞消息、心跳和业务调度。 */
    @Bean
    public ThreadPoolTaskScheduler performanceScheduler(ExecutorProperties executorProperties) {
        return scheduler(executorProperties, "nnm-performance-", 1);
    }

    /** 渠道心跳、重连和租约协调独立于慢速拉取。 */
    @Bean(name = {"lifecycleScheduler", "scheduledExecutor"})
    public ThreadPoolTaskScheduler lifecycleScheduler(ExecutorProperties executorProperties) {
        return scheduler(executorProperties, "nnm-lifecycle-",
            executorProperties.getPlatform().getScheduler().getLifecycleSize());
    }

    /** 网络刷新仍由调度线程同步执行，保留完成后延时的语义。 */
    @Bean
    public ThreadPoolTaskScheduler refreshScheduler(ExecutorProperties executorProperties) {
        ThreadPoolTaskScheduler refreshScheduler = scheduler(executorProperties, "nnm-refresh-",
            executorProperties.getPlatform().getScheduler().getRefreshSize());
        // 允许正在执行的刷新收尾。未来的刷新由下次启动重新注册，关机时不再等待下一轮。
        refreshScheduler.setExecuteExistingDelayedTasksAfterShutdownPolicy(false);
        return refreshScheduler;
    }

    /** 官方文件按顺序应用，每个节点仅运行一个轮询循环。 */
    @Bean
    public ThreadPoolTaskScheduler officialApplyScheduler(ExecutorProperties executorProperties) {
        return scheduler(executorProperties, "nnm-apply-", 1);
    }

    /** 所有本地计时器取消后立即移除等待项。 */
    private ThreadPoolTaskScheduler scheduler(ExecutorProperties executorProperties, String prefix, int poolSize) {
        executorProperties.validate();
        ThreadPoolTaskScheduler threadPoolTaskScheduler = new ThreadPoolTaskScheduler();
        threadPoolTaskScheduler.setPoolSize(poolSize);
        threadPoolTaskScheduler.setThreadNamePrefix(prefix);
        threadPoolTaskScheduler.setWaitForTasksToCompleteOnShutdown(true);
        threadPoolTaskScheduler
            .setAwaitTerminationSeconds(Math.toIntExact(executorProperties.getAwaitTermination().toSeconds()));
        threadPoolTaskScheduler.setRemoveOnCancelPolicy(true);
        return threadPoolTaskScheduler;
    }

    /** 满载时由各渠道的重连策略重试，防止建连提交占住公共调度线程。 */
    @Bean(name = "webSocketConnectExecutor", destroyMethod = "close")
    public AsyncTaskExecutor webSocketConnectExecutor(ExecutorProperties executorProperties) {
        executorProperties.validate();
        SimpleAsyncTaskExecutor executor = virtualExecutor("nnm-connect-",
            executorProperties.getVirtual().getConnectionConcurrency(), executorProperties);
        executor.setRejectTasksWhenLimitReached(true);
        return executor;
    }

    /** QQ Gateway 入站事件统一经过此执行器，满载明确拒绝，禁止协议回调线程补跑。 */
    @Bean(name = "qqOfficialInboundExecutor", destroyMethod = "close")
    public QqOfficialGatewayExecutor qqOfficialInboundExecutor(ExecutorProperties executorProperties,
        QqOfficialGatewayProperties qqOfficialGatewayProperties) {
        executorProperties.validate();
        Inbound inbound = qqOfficialGatewayProperties.inbound();
        return new QqOfficialGatewayExecutor("nnm-qq-inbound-", inbound.concurrency(), inbound.queueCapacity(),
            executorProperties.getAwaitTermination().toMillis());
    }

    /** 各页面 SSE 写入独立执行；达到并发预算时断开超额连接并由浏览器重试。 */
    @Bean(destroyMethod = "close")
    public AsyncTaskExecutor botStatusSseExecutor(ExecutorProperties executorProperties) {
        executorProperties.validate();
        SimpleAsyncTaskExecutor executor = virtualExecutor("nnm-bot-status-sse-",
            executorProperties.getVirtual().getStatusSseConcurrency(), executorProperties);
        executor.setRejectTasksWhenLimitReached(true);
        return executor;
    }

    /**
     * 返回{@code virtual}执行器。
     *
     * @param prefix 前缀
     * @param concurrency 并发度
     * @param executorProperties 配置项
     * @return {@code SimpleAsync}任务执行器
     */
    private SimpleAsyncTaskExecutor virtualExecutor(String prefix, int concurrency,
        ExecutorProperties executorProperties) {
        SimpleAsyncTaskExecutor executor = new SimpleAsyncTaskExecutor(prefix);
        executor.setVirtualThreads(true);
        // 在创建虚拟线程前背压，避免已排队的请求各自占用线程和业务对象。
        executor.setConcurrencyLimit(concurrency);
        executor.setCancelRemainingTasksOnClose(true);
        executor.setTaskTerminationTimeout(executorProperties.getAwaitTermination().toMillis());
        return executor;
    }
}
