package com.nnm.bot.core.qqofficial.message.outbound;

import com.nnm.bot.core.qqofficial.message.context.QqOfficialMessageSource;
import com.nnm.bot.core.qqofficial.constant.QqReplyConstants.SlotStatus;

import io.github.rdt.lock.LockScope;
import io.github.rdt.lock.LockKey;
import io.github.rdt.lock.RdtLock;
import com.nnm.bot.qqsdk.constant.QqOfficialChatType;
import com.nnm.bot.core.messaging.exception.BotMessageNotSentException;
import com.nnm.bot.core.messaging.model.BotMessageContext;
import com.nnm.bot.core.messaging.model.BotMessageSendPermit;
import com.nnm.bot.core.qqofficial.config.QqReplyProperties;
import io.github.rdt.lock.DistributedLockManager;
import io.github.rdt.state.SharedStateStore;
import jakarta.annotation.Resource;
import java.time.Clock;
import java.time.Duration;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.IntStream;
import java.util.concurrent.locks.ReentrantLock;
import org.springframework.stereotype.Component;

/** 一条原始消息共用一份账本；短锁只覆盖共享状态，不覆盖渲染、上传或网络发送。 */
@Component
public class QqOfficialPassiveReplyBudget {
    @Resource
    private SharedStateStore sharedStateStore;
    @Resource
    private DistributedLockManager distributedLockManager;
    @Resource
    private QqReplyProperties qqReplyProperties;
    @Resource(name = "qqReplyClock")
    private Clock clock;

    /**
     * 判断当前条件是否允许预留。
     *
     * @param context 当前操作使用的机器人消息上下文
     * @param count 数量
     * @return 当前条件是否允许预留
     */
    @RdtLock
    public boolean canReserve(BotMessageContext context, int count) {
        QqOfficialMessageSource qqOfficialMessageSource = context.nativeSource(QqOfficialMessageSource.class);
        if (qqOfficialMessageSource.messageId() == null)
            return true;
        if (!valid(context, qqOfficialMessageSource, count))
            return false;
        if (!limited(qqOfficialMessageSource.chatType()))
            return true;
        String key = key(context, qqOfficialMessageSource);
        distributedLockManager.lock(LockKey.forResource(QqOfficialPassiveReplyBudget.class, key));
        Ledger ledger = ledger(key, deadline(context, qqOfficialMessageSource));
        return live(ledger.deadline()) && ledger.slots().size() + count <= limit(qqOfficialMessageSource.chatType())
            && ledger.nextSequence() + count <= 65536;
    }

    /**
     * 返回符合当前条件的预留集合。
     *
     * @param context 当前操作使用的机器人消息上下文
     * @param count 数量
     * @return 匹配到的机器人消息发送许可列表
     */
    @RdtLock
    public List<BotMessageSendPermit> reserve(BotMessageContext context, int count) {
        if (count < 1)
            throw new IllegalArgumentException("count must be positive");
        QqOfficialMessageSource source = context.nativeSource(QqOfficialMessageSource.class);
        if (source.messageId() == null) {
            return IntStream.range(0, count).mapToObj(index -> BotMessageSendPermit.unrestricted()).toList();
        }
        if (!valid(context, source, count))
            throw unavailable();
        if (!limited(source.chatType())) {
            return IntStream.range(0, count)
                .mapToObj(index -> (BotMessageSendPermit)new WindowPermit(deadline(context, source))).toList();
        }
        String key = key(context, source);
        distributedLockManager.lock(LockKey.forResource(QqOfficialPassiveReplyBudget.class, key));
        Ledger ledger = ledger(key, deadline(context, source));
        if (!live(ledger.deadline()) || ledger.slots().size() + count > limit(source.chatType())
            || ledger.nextSequence() + count > 65536)
            throw unavailable();
        Map<String, SlotStatus> slots = new LinkedHashMap<>(ledger.slots());
        List<BotMessageSendPermit> permits = new ArrayList<>(count);
        int sequence = ledger.nextSequence();
        for (int index = 0; index < count; index++) {
            String id = UUID.randomUUID().toString();
            slots.put(id, SlotStatus.RESERVED);
            permits.add(new Permit(key, id, sequence++));
        }
        save(key, new Ledger(ledger.deadline(), sequence, slots));
        return List.copyOf(permits);
    }

    // 发送许可回调进入私有方法，不能经过 Spring 代理；短锁只保护账本写入，不覆盖平台调用。
    /**
     * 交付前再次确认并占用本轮被动回复额度。
     *
     * @param key 用于检索或存储的键
     * @param id 当前业务对象的唯一标识
     */
    private void beginSend(String key, String id) {
        try (LockScope ignored = distributedLockManager.beginScope()) {
            distributedLockManager.lock(LockKey.forResource(QqOfficialPassiveReplyBudget.class, key));
            Ledger ledger = sharedStateStore.<Ledger>get(key, Ledger.class).orElseThrow(this::unavailable);
            if (!live(ledger.deadline()) || ledger.slots().get(id) != SlotStatus.RESERVED)
                throw unavailable();
            Map<String, SlotStatus> slots = new LinkedHashMap<>(ledger.slots());
            slots.put(id, SlotStatus.USED);
            // 先持久化使用事实，再调用平台；进程崩溃或结果未知时额度仍被占用。
            save(key, new Ledger(ledger.deadline(), ledger.nextSequence(), slots));
        }
    }

    // 同一许可可能跨调用回收；在回调线程上重新建立短作用域。
    /**
     * 释放尚未进入实际平台发送的回复预留。
     *
     * @param key 用于检索或存储的键
     * @param id 当前业务对象的唯一标识
     * @param afterAttempt 之后尝试
     */
    private void release(String key, String id, boolean afterAttempt) {
        try (LockScope ignored = distributedLockManager.beginScope()) {
            distributedLockManager.lock(LockKey.forResource(QqOfficialPassiveReplyBudget.class, key));
            Ledger ledger = sharedStateStore.<Ledger>get(key, Ledger.class).orElse(null);
            if (ledger == null)
                return;
            SlotStatus status = ledger.slots().get(id);
            if (status == null || status == SlotStatus.USED && !afterAttempt)
                return;
            Map<String, SlotStatus> slots = new LinkedHashMap<>(ledger.slots());
            slots.remove(id);
            // 归还额度也不回退序号，避免平台对 msg_id + msg_seq 的去重碰撞。
            save(key, new Ledger(ledger.deadline(), ledger.nextSequence(), slots));
        }
    }

    /**
     * 判断QQ 官方被动回复预算是否满足约束。
     *
     * @param botMessageContext 机器人消息上下文
     * @param source 业务输入中的QQ 官方消息来源
     * @param count 数量
     * @return QQ 官方被动回复预算是否满足约束
     */
    private boolean valid(BotMessageContext botMessageContext, QqOfficialMessageSource source, int count) {
        return count > 0 && botMessageContext.receivedAt() > 0 && live(deadline(botMessageContext, source))
            && (!limited(source.chatType()) || count <= limit(source.chatType()));
    }

    /**
     * 计算当前消息仍可用于被动回复的截止时间。
     *
     * @param context 当前操作使用的机器人消息上下文
     * @param source 业务输入中的QQ 官方消息来源
     * @return 截止时间
     */
    private long deadline(BotMessageContext context, QqOfficialMessageSource source) {
        Duration window = source.chatType() == QqOfficialChatType.C2C ? Duration.ofHours(1) : Duration.ofMinutes(5);
        long createdAt = source.messageCreatedAt() == null ? context.receivedAt()
            : Math.min(context.receivedAt(), source.messageCreatedAt().toEpochMilli());
        return createdAt + window.minus(qqReplyProperties.getSafetyMargin()).toMillis();
    }

    /**
     * 检查{@code live}是否满足条件。
     *
     * @param deadline 截止时间
     * @return 检查通过时返回 true
     */
    private boolean live(long deadline) {
        return clock.millis() < deadline;
    }

    /**
     * 返回{@code ledger}。
     *
     * @param key 用于检索或存储的键
     * @param deadline 截止时间
     * @return {@code Ledger}
     */
    private Ledger ledger(String key, long deadline) {
        // 重复事件或另一实例的接收时间不同，不能据此重建账本、延长时限或重置次数。
        return sharedStateStore.<Ledger>get(key, Ledger.class).map(
            existing -> new Ledger(Math.min(existing.deadline(), deadline), existing.nextSequence(), existing.slots()))
            .orElseGet(() -> new Ledger(deadline, 1, Map.of()));
    }

    /**
     * 保存QQ 官方被动回复预算。
     *
     * @param key 用于检索或存储的键
     * @param ledger {@code ledger}
     */
    private void save(String key, Ledger ledger) {
        Duration ttl = Duration.ofMillis(Math.max(1, ledger.deadline() - clock.millis()))
            .plus(qqReplyProperties.getLedgerRetention());
        sharedStateStore.put(key, ledger, ttl);
    }

    /**
     * 提供对象在相应命名空间下的键。
     *
     * @param context 当前操作使用的机器人消息上下文
     * @param source 业务输入中的QQ 官方消息来源
     * @return 对象在相应命名空间下的键
     */
    private String key(BotMessageContext context, QqOfficialMessageSource source) {
        String identity =
            context.botAccountId() + '\n' + source.chatType() + '\n' + source.targetId() + '\n' + source.messageId();
        try {
            return "qq-passive-reply:" + HexFormat.of()
                .formatHex(MessageDigest.getInstance("SHA-256").digest(identity.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is unavailable", exception);
        }
    }

    /**
     * 检查受限的是否满足条件。
     *
     * @param type 类型
     * @return 检查通过时返回 true
     */
    private boolean limited(QqOfficialChatType type) {
        return type == QqOfficialChatType.C2C || type == QqOfficialChatType.GROUP;
    }

    /**
     * 计算或读取上限。
     *
     * @param type 类型
     * @return 上限
     */
    private int limit(QqOfficialChatType type) {
        return type == QqOfficialChatType.C2C ? qqReplyProperties.getC2cReplyLimit()
            : qqReplyProperties.getGroupReplyLimit();
    }

    /**
     * 返回{@code unavailable}。
     *
     * @return 机器人消息不{@code Sent}异常
     */
    private BotMessageNotSentException unavailable() {
        return new BotMessageNotSentException("QQ reply window or remaining reply quota is insufficient");
    }

    public record Ledger(long deadline, int nextSequence, Map<String, SlotStatus> slots) {
        /**
         * 初始化QQ 官方被动回复预算{@code Ledger}持有的状态与依赖。
         *
         * @param deadline 截止时间
         * @param nextSequence 下一个序号
         * @param slots {@code slots}
         */
        public Ledger {
            slots = Map.copyOf(slots);
        }
    }

    private final class WindowPermit implements BotMessageSendPermit {
        private final long deadline;

        /**
         * 初始化QQ 官方被动回复预算窗口许可持有的状态与依赖。
         *
         * @param deadline 截止时间
         */
        private WindowPermit(long deadline) {
            this.deadline = deadline;
        }

        /**
         * 返回当前回复在平台提交顺序中的消息序号。
         *
         * @return 消息序号
         */
        @Override
        public Integer messageSequence() {
            return null;
        }

        /** 在发送前检查本次操作仍满足平台的发送条件。 */
        @Override
        public void beforeSend() {
            if (!live(deadline))
                throw unavailable();
        }

        /** QQ 官方被动回复预算窗口许可在此实现中无需执行额外操作。 */
        @Override
        public void rejected() {}

        /** QQ 官方被动回复预算窗口许可在此实现中无需执行额外操作。 */
        @Override
        public void close() {}
    }

    private final class Permit implements BotMessageSendPermit {
        private final ReentrantLock permitLock = new ReentrantLock();

        private final String key;
        private final String id;
        private final int sequence;
        private boolean attempted;
        private boolean closed;

        /**
         * 初始化许可持有的状态与依赖。
         *
         * @param key 用于检索或存储的键
         * @param id 当前业务对象的唯一标识
         * @param sequence 序号
         */
        private Permit(String key, String id, int sequence) {
            this.key = key;
            this.id = id;
            this.sequence = sequence;
        }

        /**
         * 返回当前回复在平台提交顺序中的消息序号。
         *
         * @return 消息序号
         */
        @Override
        public Integer messageSequence() {
            return sequence;
        }

        /** 在发送前检查本次操作仍满足平台的发送条件。 */
        @Override
        public void beforeSend() {
            permitLock.lock();
            try {
                if (attempted || closed)
                    throw unavailable();
                // Redis 写入确认后才允许提交请求；不确定写入的 USED 槽由 close 保守保留。
                beginSend(key, id);
                attempted = true;
            } finally {
                permitLock.unlock();
            }
        }

        /** 处理已拒绝相关状态。 */
        @Override
        public void rejected() {
            permitLock.lock();
            try {
                if (closed)
                    return;
                closed = true;
                release(key, id, attempted);
            } finally {
                permitLock.unlock();
            }
        }

        /** 释放许可持有的资源。 */
        @Override
        public void close() {
            permitLock.lock();
            try {
                if (!attempted)
                    rejected();
            } finally {
                permitLock.unlock();
            }
        }
    }

}
