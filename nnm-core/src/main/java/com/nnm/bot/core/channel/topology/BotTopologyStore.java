package com.nnm.bot.core.channel.topology;

import jakarta.annotation.PostConstruct;
import jakarta.annotation.Resource;
import java.time.Duration;
import java.util.Optional;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.LongSupplier;
import org.springframework.stereotype.Component;

/** 缓存完整的渠道拓扑。命令准入限制快照年龄，连接协调保留最近一次有效拓扑。 */
@Component
public class BotTopologyStore {
    private static final long COMMAND_MAX_AGE_NANOS = Duration.ofMinutes(2).toNanos();
    private final ReentrantLock refreshLock = new ReentrantLock();
    private LongSupplier nanoTime = System::nanoTime;

    /** 从管理模块加载持久化渠道与作用域配置。 */
    @Resource
    private BotTopologyLoader botTopologyLoader;
    /** 完整快照与本轮加载起点同时发布。 */
    private volatile LoadedTopology latest;

    /** 启动时加载首份拓扑，后续加载失败时保留上一份的刷新期限。 */
    @PostConstruct
    public void refresh() {
        refreshLock.lock();
        try {
            long started = nanoTime.getAsLong();
            BotTopologySnapshot loaded = botTopologyLoader.load();
            LoadedTopology previous = latest;
            if (previous != null && previous.snapshot().version().equals(loaded.version())) {
                loaded = previous.snapshot();
            }
            latest = new LoadedTopology(loaded, started);
        } finally {
            refreshLock.unlock();
        }
    }

    /**
     * 收到新版本或当前快照已超过命令使用期限时，重新从数据源加载。
     *
     * @param version 广播的目标版本
     */
    public void refreshIfChanged(String version) {
        refreshLock.lock();
        try {
            if (freshSnapshot().filter(snapshot -> snapshot.version().equals(version)).isEmpty()) {
                refresh();
            }
        } finally {
            refreshLock.unlock();
        }
    }

    /**
     * 返回连接协调可以继续使用的最后一份完整快照。
     *
     * @return 已发布的拓扑快照
     */
    public BotTopologySnapshot snapshot() {
        return latest.snapshot();
    }

    /**
     * 返回命令准入可使用的快照，刷新失败时最多使用两分钟。
     *
     * @return 未过期的绑定和渠道视图
     */
    public Optional<BotTopologySnapshot> freshSnapshot() {
        LoadedTopology current = latest;
        return current != null && nanoTime.getAsLong() - current.loadedAtNanos() < COMMAND_MAX_AGE_NANOS
            ? Optional.of(current.snapshot()) : Optional.empty();
    }

    /** 包含同一轮数据库读取的数据和计时起点。 */
    private record LoadedTopology(BotTopologySnapshot snapshot, long loadedAtNanos) {
    }
}
