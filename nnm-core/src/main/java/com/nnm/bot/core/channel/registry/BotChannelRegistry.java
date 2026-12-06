package com.nnm.bot.core.channel.registry;

import cn.hutool.core.text.CharSequenceUtil;

import java.util.Objects;
import cn.hutool.core.util.ObjUtil;

import cn.hutool.core.collection.CollUtil;
import com.nnm.bot.common.error.BusinessException;
import com.nnm.bot.core.channel.model.BotChannelKey;
import com.nnm.bot.core.channel.model.BotChannelSnapshot;
import com.nnm.bot.core.channel.constant.BotChannelCapability;
import com.nnm.bot.core.channel.constant.BotChannelErrorCode;
import com.nnm.bot.core.channel.constant.BotChannelStatus;
import org.springframework.stereotype.Component;
import org.springframework.util.Assert;

import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;
import java.util.concurrent.locks.ReentrantLock;

/** 统一保存渠道实例身份、能力和易变运行状态。 */
@Component
public class BotChannelRegistry {
    private final ReentrantLock registrationLock = new ReentrantLock();

    private final ConcurrentHashMap<BotChannelKey, MutableChannel> channels = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, BotChannelKey> instanceKeys = new ConcurrentHashMap<>();
    private final CopyOnWriteArrayList<Consumer<BotChannelSnapshot>> listeners = new CopyOnWriteArrayList<>();

    /**
     * 处理{@code register}相关状态。
     *
     * @param instanceId 实例标识
     * @param key 用于检索或存储的键
     * @param capabilities 能力集合
     * @param enabled 启用
     */
    public void register(String instanceId, BotChannelKey key, Set<BotChannelCapability> capabilities,
        boolean enabled) {
        registrationLock.lock();
        try {
            Assert.hasText(instanceId, "instanceId must not be blank");
            Assert.notNull(key, "key must not be null");
            Set<BotChannelCapability> safeCapabilities =
                CollUtil.isEmpty(capabilities) ? Set.of() : Set.copyOf(capabilities);
            String normalizedInstanceId = CharSequenceUtil.trim(instanceId);
            BotChannelKey existingKey = instanceKeys.get(normalizedInstanceId);
            if (ObjUtil.isNotNull(existingKey) && !existingKey.equals(key)) {
                throw new BusinessException(BotChannelErrorCode.INSTANCE_KEY_CONFLICT);
            }
            MutableChannel newChannel = new MutableChannel(normalizedInstanceId, key, safeCapabilities,
                enabled ? BotChannelStatus.DISCONNECTED : BotChannelStatus.DISABLED);
            MutableChannel previous = channels.putIfAbsent(key, newChannel);
            if (ObjUtil.isNotNull(previous) && !previous.instanceId.equals(newChannel.instanceId)) {
                throw new BusinessException(BotChannelErrorCode.ACCOUNT_KEY_CONFLICT);
            }
            instanceKeys.putIfAbsent(normalizedInstanceId, key);
        } finally {
            registrationLock.unlock();
        }
    }

    /**
     * 注册{@code If}缺失。
     *
     * @param instanceId 实例标识
     * @param key 用于检索或存储的键
     * @param capabilities 能力集合
     * @param enabled 启用
     */
    public void registerIfAbsent(String instanceId, BotChannelKey key, Set<BotChannelCapability> capabilities,
        boolean enabled) {
        registrationLock.lock();
        try {
            if (!channels.containsKey(key)) {
                register(instanceId, key, capabilities, enabled);
            }
        } finally {
            registrationLock.unlock();
        }
    }

    /**
     * 处理{@code connecting}相关状态。
     *
     * @param key 用于检索或存储的键
     */
    public void connecting(BotChannelKey key) {
        update(key, BotChannelStatus.CONNECTING, null);
    }

    /**
     * 处理{@code connected}相关状态。
     *
     * @param key 用于检索或存储的键
     */
    public void connected(BotChannelKey key) {
        update(key, BotChannelStatus.CONNECTED, null);
    }

    /**
     * 处理{@code disconnected}相关状态。
     *
     * @param key 用于检索或存储的键
     */
    public void disconnected(BotChannelKey key) {
        update(key, BotChannelStatus.DISCONNECTED, null);
    }

    /**
     * 处理已停止相关状态。
     *
     * @param instanceId 实例标识
     */
    public void stopped(String instanceId) {
        BotChannelKey key = instanceKeys.get(normalizeInstanceId(instanceId));
        if (ObjUtil.isNotNull(key)) {
            update(key, BotChannelStatus.STOPPED, null);
        }
    }

    /**
     * 处理{@code stopping}相关状态。
     *
     * @param key 用于检索或存储的键
     */
    public void stopping(BotChannelKey key) {
        update(key, BotChannelStatus.STOPPING, null);
    }

    /**
     * 启动{@code Failed}。
     *
     * @param key 用于检索或存储的键
     * @param error 触发本次处理的异常或失败原因
     */
    public void startFailed(BotChannelKey key, Throwable error) {
        update(key, BotChannelStatus.START_FAILED, ObjUtil.isNull(error) ? null : error.getMessage());
    }

    /**
     * 处理{@code failed}相关状态。
     *
     * @param key 用于检索或存储的键
     * @param error 触发本次处理的异常或失败原因
     */
    public void failed(BotChannelKey key, Throwable error) {
        update(key, BotChannelStatus.ERROR, ObjUtil.isNull(error) ? null : error.getMessage());
    }

    /**
     * 处理{@code unregister}相关状态。
     *
     * @param instanceId 实例标识
     */
    public void unregister(String instanceId) {
        registrationLock.lock();
        try {
            BotChannelKey key = instanceKeys.remove(normalizeInstanceId(instanceId));
            if (ObjUtil.isNotNull(key)) {
                channels.remove(key);
            }
        } finally {
            registrationLock.unlock();
        }
    }

    /**
     * 检查{@code contains}是否满足条件。
     *
     * @param key 用于检索或存储的键
     * @return 检查通过时返回 true
     */
    public boolean contains(BotChannelKey key) {
        return channels.containsKey(key);
    }

    /**
     * 判断当前实现是否支持指定能力。
     *
     * @param key 用于检索或存储的键
     * @param capability 能力
     * @return 当前实现是否支持指定能力
     */
    public boolean supports(BotChannelKey key, BotChannelCapability capability) {
        Assert.notNull(key, "key must not be null");
        Assert.notNull(capability, "capability must not be null");
        MutableChannel channel = channels.get(key);
        return ObjUtil.isNotNull(channel) && channel.capabilities.contains(capability);
    }

    /**
     * 查找机器人渠道注册表。
     *
     * @param key 用于检索或存储的键
     * @return 匹配到的结果，找不到时为空
     */
    public Optional<BotChannelSnapshot> find(BotChannelKey key) {
        Assert.notNull(key, "key must not be null");
        MutableChannel channel = channels.get(key);
        return ObjUtil.isNull(channel) ? Optional.empty() : Optional.of(channel.snapshot());
    }

    /**
     * 返回符合当前条件的快照集合。
     *
     * @return 匹配到的机器人渠道快照列表
     */
    public List<BotChannelSnapshot> snapshots() {
        return channels.values().stream().map(MutableChannel::snapshot)
            .sorted(Comparator.comparing(BotChannelSnapshot::instanceId)).toList();
    }

    /**
     * 订阅运行状态变化。订阅者只收到实际状态或错误信息变化，避免重连调度造成 大量重复事件；连接关闭后由订阅者显式释放。
     */
    public Subscription subscribe(Consumer<BotChannelSnapshot> listener) {
        Assert.notNull(listener, "listener must not be null");
        listeners.add(listener);
        return () -> listeners.remove(listener);
    }

    /**
     * 更新机器人渠道注册表。
     *
     * @param key 用于检索或存储的键
     * @param status 状态
     * @param error 触发本次处理的异常或失败原因
     */
    private void update(BotChannelKey key, BotChannelStatus status, String error) {
        MutableChannel channel = channels.get(key);
        if (ObjUtil.isNull(channel)) {
            return;
        }
        BotChannelSnapshot botChannelSnapshot = channel.update(status, error);
        if (ObjUtil.isNull(botChannelSnapshot)) {
            return;
        }
        listeners.forEach(listener -> {
            try {
                listener.accept(botChannelSnapshot);
            } catch (RuntimeException ignored) {
                // 单个管理端订阅异常不能影响机器人连接线程的状态登记。
            }
        });
    }

    /**
     * 规范化实例标识。
     *
     * @param instanceId 实例标识
     * @return 对应的规范化实例标识
     */
    private static String normalizeInstanceId(String instanceId) {
        Assert.hasText(instanceId, "instanceId must not be blank");
        return CharSequenceUtil.trim(instanceId);
    }

    private static final class MutableChannel {
        private final ReentrantLock stateLock = new ReentrantLock();

        private final String instanceId;
        private final BotChannelKey key;
        private final Set<BotChannelCapability> capabilities;
        private volatile BotChannelStatus status;
        private volatile Instant statusChangedAt = Instant.now();
        private volatile String lastError;

        /**
         * 初始化机器人渠道注册表可变渠道持有的状态与依赖。
         *
         * @param instanceId 实例标识
         * @param key 用于检索或存储的键
         * @param capabilities 能力集合
         * @param status 状态
         */
        private MutableChannel(String instanceId, BotChannelKey key, Set<BotChannelCapability> capabilities,
            BotChannelStatus status) {
            this.instanceId = instanceId;
            this.key = key;
            this.capabilities = capabilities;
            this.status = status;
        }

        /**
         * 更新机器人渠道快照。
         *
         * @param status 状态
         * @param error 触发本次处理的异常或失败原因
         * @return 匹配或构造出的结果，无法取得时返回 null
         */
        private BotChannelSnapshot update(BotChannelStatus status, String error) {
            stateLock.lock();
            try {
                if (this.status == BotChannelStatus.DISABLED) {
                    return null;
                }
                if (this.status == status && Objects.equals(this.lastError, error)) {
                    return null;
                }
                this.status = status;
                this.statusChangedAt = Instant.now();
                if (status == BotChannelStatus.CONNECTED) {
                    this.lastError = null;
                } else if (status == BotChannelStatus.STOPPED) {
                    this.lastError = null;
                } else if (ObjUtil.isNotNull(error)) {
                    this.lastError = error;
                }
                return snapshot();
            } finally {
                stateLock.unlock();
            }
        }

        /**
         * 根据当前可变状态生成可供调用方读取的渠道快照。
         *
         * @return 机器人渠道快照
         */
        private BotChannelSnapshot snapshot() {
            return new BotChannelSnapshot(instanceId, key, capabilities, status, statusChangedAt, lastError);
        }
    }

    @FunctionalInterface
    public interface Subscription {

        /** 释放订阅持有的资源。 */
        void close();
    }
}
