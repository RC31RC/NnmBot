package com.nnm.bot.admin.service.bot.channel.impl;

import com.nnm.bot.admin.service.bot.channel.BotChannelStatusService;
import com.nnm.bot.core.channel.model.BotChannelSnapshot;
import com.nnm.bot.core.channel.registry.BotChannelRegistry.Subscription;
import jakarta.annotation.Resource;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.Consumer;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.task.TaskExecutor;
import org.springframework.stereotype.Service;

/** 每个实例采集一次共享状态；每条 SSE 连接独立发送并合并待发快照。 */
@Slf4j
@Service
public class BotChannelStatusBroadcaster {
    private final ReentrantLock refreshLock = new ReentrantLock();
    private final List<Listener> listeners = new CopyOnWriteArrayList<>();
    private List<BotChannelSnapshot> latest;

    /** 读取属于各节点的运行状态和数据库中的机器人配置。 */
    @Resource
    private BotChannelStatusService botChannelStatusService;
    /** 有界 SSE 发送执行器，隔离慢连接与采集调度。 */
    @Resource(name = "botStatusSseExecutor")
    private TaskExecutor deliveries;

    /**
     * 建立订阅并按采集顺序交付首屏和后续状态。
     *
     * @param updates 写入单条机器人状态
     * @param keepAlive 写入保活事件
     * @param errors 处理该连接的发送失败
     * @return 释放订阅的句柄
     */
    public Subscription subscribe(Consumer<BotChannelSnapshot> updates, Runnable keepAlive,
        Consumer<Throwable> errors) {
        refreshLock.lock();
        try {
            if (listeners.isEmpty() || latest == null) {
                latest = List.copyOf(botChannelStatusService.snapshots());
            }
            Listener listener = new Listener(updates, keepAlive, errors);
            listeners.add(listener);
            listener.offer(latest, false);
            return listener;
        } finally {
            refreshLock.unlock();
        }
    }

    /** 采集一次状态并覆盖每个订阅正在排队的旧快照。 */
    public void refresh() {
        refreshLock.lock();
        try {
            if (listeners.isEmpty()) {
                latest = null;
                return;
            }
            List<BotChannelSnapshot> collected;
            try {
                collected = List.copyOf(botChannelStatusService.snapshots());
            } catch (RuntimeException failure) {
                // 数据源短暂不可用时保留当前展示，下一轮重试。
                log.warn("机器人共享状态采集失败", failure);
                return;
            }
            if (!collected.equals(latest)) {
                latest = collected;
                listeners.forEach(listener -> listener.offer(collected, false));
            }
        } finally {
            refreshLock.unlock();
        }
    }

    /** 合并同一连接等待中的保活事件，保活和状态共用一个发送顺序。 */
    public void heartbeat() {
        listeners.forEach(listener -> listener.offer(null, true));
    }

    /** 每条连接只有一个发送者，积压时最多保留一份完整状态和一次心跳。 */
    private final class Listener implements Subscription {
        private final Consumer<BotChannelSnapshot> updates;
        private final Runnable keepAlive;
        private final Consumer<Throwable> errors;
        private final ReentrantLock stateLock = new ReentrantLock();
        private final Map<String, BotChannelSnapshot> sent = new HashMap<>();
        private List<BotChannelSnapshot> pending;
        private boolean pendingHeartbeat;
        private boolean running;
        private boolean closed;

        /**
         * 初始化机器人渠道状态广播器监听器持有的状态与依赖。
         *
         * @param updates {@code updates}
         * @param keepAlive 保活
         * @param errors 错误集合
         */
        private Listener(Consumer<BotChannelSnapshot> updates, Runnable keepAlive, Consumer<Throwable> errors) {
            this.updates = updates;
            this.keepAlive = keepAlive;
            this.errors = errors;
        }

        /**
         * 处理{@code offer}相关状态。
         *
         * @param snapshots 快照集合
         * @param heartbeat {@code heartbeat}
         */
        private void offer(List<BotChannelSnapshot> snapshots, boolean heartbeat) {
            stateLock.lock();
            try {
                if (closed) {
                    return;
                }
                if (snapshots != null) {
                    pending = snapshots;
                }
                pendingHeartbeat |= heartbeat;
                if (running) {
                    return;
                }
                running = true;
            } finally {
                stateLock.unlock();
            }
            try {
                deliveries.execute(this::drain);
            } catch (RejectedExecutionException failure) {
                fail(failure);
            }
        }

        /** 处理{@code drain}相关状态。 */
        private void drain() {
            try {
                while (true) {
                    List<BotChannelSnapshot> snapshots;
                    boolean heartbeat;
                    stateLock.lock();
                    try {
                        if (closed || (pending == null && !pendingHeartbeat)) {
                            running = false;
                            return;
                        }
                        snapshots = pending;
                        heartbeat = pendingHeartbeat;
                        pending = null;
                        pendingHeartbeat = false;
                    } finally {
                        stateLock.unlock();
                    }
                    if (snapshots != null) {
                        sendChanges(snapshots);
                    }
                    if (heartbeat) {
                        keepAlive.run();
                    }
                }
            } catch (RuntimeException failure) {
                fail(failure);
            }
        }

        /**
         * 发送变更。
         *
         * @param snapshots 快照集合
         */
        private void sendChanges(List<BotChannelSnapshot> snapshots) {
            Map<String, BotChannelSnapshot> current = new HashMap<>();
            for (BotChannelSnapshot botChannelSnapshot : snapshots) {
                current.put(botChannelSnapshot.instanceId(), botChannelSnapshot);
                if (!botChannelSnapshot.equals(sent.get(botChannelSnapshot.instanceId()))) {
                    updates.accept(botChannelSnapshot);
                }
            }
            sent.clear();
            sent.putAll(current);
        }

        /**
         * 关闭{@code fail}。
         *
         * @param failure 触发本次处理的异常或失败原因
         */
        private void fail(RuntimeException failure) {
            close();
            try {
                errors.accept(failure);
            } catch (RuntimeException callbackFailure) {
                log.debug("机器人状态订阅清理失败", callbackFailure);
            }
        }

        /** 关闭机器人渠道状态广播器监听器，释放监听或订阅资源。 */
        @Override
        public void close() {
            stateLock.lock();
            try {
                closed = true;
                pending = null;
                pendingHeartbeat = false;
                listeners.remove(this);
            } finally {
                stateLock.unlock();
            }
        }
    }
}
