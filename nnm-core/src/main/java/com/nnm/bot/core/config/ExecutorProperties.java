package com.nnm.bot.core.config;

import cn.hutool.core.util.ObjUtil;
import com.nnm.bot.core.render.config.RenderProperties;
import java.time.Duration;
import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;

/** 虚拟线程、平台线程、命令入口和计算任务的线程与队列预算。 */
@ConfigurationProperties(prefix = "nnm.executor")
public class ExecutorProperties {

    private final Virtual virtual = new Virtual();
    private final Platform platform = new Platform();
    private final CommandIngress commandIngress = new CommandIngress();
    private final Computation computation = new Computation();
    /** 应用关闭时等待任务退出的最长时长。 */
    private Duration awaitTermination = Duration.ofSeconds(30);

    /**
     * 读取{@code virtual}。
     *
     * @return {@code Virtual}
     */
    public Virtual getVirtual() {
        return virtual;
    }

    /**
     * 读取平台。
     *
     * @return 平台
     */
    public Platform getPlatform() {
        return platform;
    }

    /**
     * 读取命令接入。
     *
     * @return 命令接入
     */
    public CommandIngress getCommandIngress() {
        return commandIngress;
    }

    /**
     * 读取计算密集任务线程池的配置。
     *
     * @return 计算任务
     */
    public Computation getComputation() {
        return computation;
    }

    /**
     * 读取{@code awaitTermination}。
     *
     * @return 时长
     */
    public Duration getAwaitTermination() {
        return awaitTermination;
    }

    /**
     * 更新{@code awaitTermination}。
     *
     * @param awaitTermination 本次操作使用的{@code awaitTermination}
     */
    public void setAwaitTermination(Duration awaitTermination) {
        this.awaitTermination = awaitTermination;
    }

    /**
     * 校验线程数、队列容量和等待时长之间的约束。
     *
     * @throws IllegalArgumentException 任一执行器容量或时限无效
     */
    public void validate() {
        Task task = platform.task;
        if (task.getCoreSize() < 1) {
            throw new IllegalArgumentException("nnm.executor.platform.task.core-size must be at least 1");
        }
        if (task.maxSize < task.getCoreSize()) {
            throw new IllegalArgumentException(
                "nnm.executor.platform.task.max-size must be greater than or equal to core-size");
        }
        if (task.queueCapacity < 0) {
            throw new IllegalArgumentException("nnm.executor.platform.task.queue-capacity must not be negative");
        }
        if (ObjUtil.isNull(task.keepAlive) || task.keepAlive.isNegative()) {
            throw new IllegalArgumentException("nnm.executor.platform.task.keep-alive must not be negative");
        }
        if (platform.adminWorkers < 1 || platform.adminQueueCapacity < 0) {
            throw new IllegalArgumentException("Invalid nnm.executor.platform admin capacity");
        }
        if (platform.scheduler.lifecycleSize < 1 || platform.scheduler.refreshSize < 1) {
            throw new IllegalArgumentException("Invalid nnm.executor.platform.scheduler capacity");
        }
        if (platform.scheduler.poolSize < 1) {
            throw new IllegalArgumentException("nnm.executor.platform.scheduler.pool-size must be at least 1");
        }
        if (ObjUtil.isNull(awaitTermination) || awaitTermination.isNegative()) {
            throw new IllegalArgumentException("nnm.executor.await-termination must not be negative");
        }
        if (virtual.applicationConcurrency < 1) {
            throw new IllegalArgumentException("nnm.executor.virtual.application-concurrency must be at least 1");
        }
        if (virtual.watchDeliveryConcurrency < 1 || virtual.snapshotConcurrency < 1)
            throw new IllegalArgumentException("Watch delivery and snapshot concurrency must be positive");
        if (virtual.connectionConcurrency < 1) {
            throw new IllegalArgumentException("nnm.executor.virtual.connection-concurrency must be at least 1");
        }
        if (virtual.statusSseConcurrency < 1) {
            throw new IllegalArgumentException("nnm.executor.virtual.status-sse-concurrency must be at least 1");
        }
        if (commandIngress.queueCapacity < 1 || commandIngress.maxMessageBytes < 1
            || commandIngress.maxPendingBytes < commandIngress.maxMessageBytes || commandIngress.maxQueueWait == null
            || commandIngress.maxQueueWait.toMillis() < 1) {
            throw new IllegalArgumentException("Invalid nnm.executor.command-ingress capacity or timing");
        }
        if (computation.ocrInFlight < 1 || computation.maxQueueWait == null || computation.maxQueueWait.toMillis() < 1
            || computation.resultTimeout == null || computation.resultTimeout.compareTo(computation.maxQueueWait) < 0) {
            throw new IllegalArgumentException("Invalid nnm.executor.computation capacity or timing");
        }
    }

    /** 虚拟线程执行器及其有界入站队列预算。 */
    @Getter
    @Setter
    public static class Virtual {
        private int applicationConcurrency = 64;
        /** 每实例同时推送的群数，队列在订阅匹配线程施加背压。 */
        private int watchDeliveryConcurrency = 2;
        /** 单实例跨数据集重建并发。同一数据集仍串行。 */
        private int snapshotConcurrency = Runtime.getRuntime().availableProcessors() >= 8
            && Runtime.getRuntime().maxMemory() >= 4L * 1024 * 1024 * 1024 ? 2 : 1;
        private int connectionConcurrency = 4;
        private int statusSseConcurrency = 32;
    }

    /** 平台线程执行器预算。 */
    @Getter
    @Setter
    public static class Platform {
        /** 后台长任务并发和突发提交的队列容量。 */
        private int adminWorkers = 4;
        private int adminQueueCapacity = 64;
        private final Task task = new Task();
        private final Scheduler scheduler = new Scheduler();

        /**
         * 读取任务。
         *
         * @return 任务
         */
        public Task getTask() {
            return task;
        }

        /**
         * 读取{@code scheduler}。
         *
         * @return {@code Scheduler}
         */
        public Scheduler getScheduler() {
            return scheduler;
        }
    }

    /** CPU 密集型通用任务池参数。 */
    public static class Task {

        // 默认覆盖所有浏览器工作槽，避免只有等队列占满才开始利用额外的处理器。
        private Integer coreSize;
        private int maxSize =
            Math.max(Math.min(2, Runtime.getRuntime().availableProcessors()), RenderProperties.Playwright
                .recommendedWorkers(Runtime.getRuntime().availableProcessors(), Runtime.getRuntime().maxMemory()));
        private int queueCapacity = 4;
        private Duration keepAlive = Duration.ofSeconds(60);

        /** 并行卡片数量同时受平台线程和本机 Chromium 进程预算限制。 */
        public int renderWorkers(RenderProperties renderProperties) {
            return Math.min(maxSize, renderProperties.getPlaywright().getWorkers());
        }

        /** 渲染运行与等待共享的总许可，底层队列不额外增加业务容量。 */
        public int imageCapacity() {
            return Math.addExact(maxSize, queueCapacity);
        }

        /**
         * 读取{@code core}大小。
         *
         * @return {@code Core}大小
         */
        public int getCoreSize() {
            return coreSize == null ? maxSize : coreSize;
        }

        /**
         * 更新{@code core}大小。
         *
         * @param coreSize {@code core}大小
         */
        public void setCoreSize(int coreSize) {
            this.coreSize = coreSize;
        }

        /**
         * 读取最大大小。
         *
         * @return 最大大小
         */
        public int getMaxSize() {
            return maxSize;
        }

        /**
         * 更新最大大小。
         *
         * @param maxSize 最大大小
         */
        public void setMaxSize(int maxSize) {
            this.maxSize = maxSize;
        }

        /**
         * 读取队列容量。
         *
         * @return 队列容量
         */
        public int getQueueCapacity() {
            return queueCapacity;
        }

        /**
         * 更新队列容量。
         *
         * @param queueCapacity 队列容量
         */
        public void setQueueCapacity(int queueCapacity) {
            this.queueCapacity = queueCapacity;
        }

        /**
         * 读取保活。
         *
         * @return 时长
         */
        public Duration getKeepAlive() {
            return keepAlive;
        }

        /**
         * 更新保活。
         *
         * @param keepAlive 本次操作使用的保活
         */
        public void setKeepAlive(Duration keepAlive) {
            this.keepAlive = keepAlive;
        }
    }

    /** 本地定时调度线程数。 */
    @Getter
    @Setter
    public static class Scheduler {
        /** 心跳、重连与机器人租约协调的独立线程数。 */
        private int lifecycleSize = 2;
        /** 外部数据刷新调度线程数。 */
        private int refreshSize = 2;

        private int poolSize = 2;

        /**
         * 读取池大小。
         *
         * @return 池大小
         */
        public int getPoolSize() {
            return poolSize;
        }

        /**
         * 更新池大小。
         *
         * @param poolSize 池大小
         */
        public void setPoolSize(int poolSize) {
            this.poolSize = poolSize;
        }
    }

    /** 命令入口排队容量、消息大小和等待预算。 */
    @Getter
    @Setter
    public static class CommandIngress {
        /** 包含派发器暂存但尚未开始的任务，不包含正在执行的命令。 */
        private int queueCapacity = 32;
        /** 单条待派发命令载荷的最大字节数。 */
        private int maxMessageBytes = 32 * 1024;
        /** 编码载荷预留，不是 JVM 堆大小。 */
        private long maxPendingBytes = 2 * 1024 * 1024;
        /** 等待命令进入处理队列的最长时长。 */
        private Duration maxQueueWait = Duration.ofSeconds(10);
    }

    /** OCR 等同步计算任务的在途量与等待预算。 */
    @Getter
    @Setter
    public static class Computation {
        /** 完整 OCR 任务（排队与执行），不是原生引擎内部线程数。 */
        private int ocrInFlight = 1;
        /** 计算任务允许在执行前等待的最长时长。 */
        private Duration maxQueueWait = Duration.ofSeconds(5);
        /** 调用方等待最终计算结果的最长时长。 */
        private Duration resultTimeout = Duration.ofSeconds(30);
    }
}
