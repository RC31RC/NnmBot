package com.nnm.bot.core.onebot.connection;

import cn.hutool.core.text.CharSequenceUtil;

import com.nnm.bot.core.onebot.constant.OneBotConstants.StatusAction;

import cn.hutool.core.util.ObjUtil;

import com.nnm.bot.core.channel.model.BotChannelKey;
import com.nnm.bot.core.channel.port.BotChannelConnector;
import com.nnm.bot.core.channel.runtime.ClusterBotRuntime;
import org.springframework.beans.factory.ObjectProvider;
import java.util.function.BooleanSupplier;
import com.nnm.bot.core.channel.model.BotChannelInstanceRecord;
import com.nnm.bot.core.channel.registry.BotChannelRegistry;
import com.nnm.bot.common.error.BusinessException;
import com.nnm.bot.core.onebot.constant.OneBotErrorCode;
import com.nnm.bot.core.channel.constant.BotPlatform;
import com.nnm.bot.core.onebot.config.OneBotProperties;
import com.mikuac.shiro.common.utils.JsonObjectWrapper;
import com.mikuac.shiro.common.utils.JsonUtils;
import jakarta.annotation.PreDestroy;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.SmartLifecycle;
import org.springframework.core.NestedExceptionUtils;
import org.springframework.http.HttpHeaders;
import org.springframework.core.task.AsyncTaskExecutor;
import org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.WebSocketHttpHeaders;
import org.springframework.web.socket.WebSocketMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.client.standard.StandardWebSocketClient;
import org.springframework.web.socket.handler.ConcurrentWebSocketSessionDecorator;
import org.springframework.web.socket.handler.WebSocketHandlerDecorator;

import java.io.EOFException;
import java.io.IOException;
import java.net.ConnectException;
import java.net.SocketTimeoutException;
import java.net.URI;
import java.net.UnknownHostException;
import java.time.Duration;
import javax.net.ssl.SSLException;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.stream.Collectors;
import java.util.concurrent.locks.ReentrantLock;

/**
 * 管理数据库配置的 OneBot 正向 WebSocket 连接。
 *
 * <p>
 * 同一连接地址可以上报多个已配置账号；连接生命周期按实例标识管理， 实际消息发送和状态登记仍按平台账号路由。
 * </p>
 */
@Slf4j
@Component
public class OneBotWebSocketClient implements SmartLifecycle, BotChannelConnector {
    /** 只合并同一连接的重复告警，不改变重连间隔或租约。 */
    private static final long FAILURE_LOG_INTERVAL_NANOS = Duration.ofMinutes(1).toNanos();
    private final ReentrantLock lifecycleLock = new ReentrantLock();

    /**
     * 提供该实现适用的机器人渠道平台。
     *
     * @return 该实现适用的机器人渠道平台
     */
    @Override
    public BotPlatform platform() {
        return BotPlatform.ONEBOT;
    }

    @Resource
    private MultiOneBotWebSocketClientHandler multiOneBotWebSocketClientHandler;
    @Resource(name = "scheduledExecutor")
    private ThreadPoolTaskScheduler threadPoolTaskScheduler;
    @Resource(name = "webSocketConnectExecutor")
    private AsyncTaskExecutor taskExecutor;
    @Resource
    private BotChannelRegistry botChannelRegistry;
    @Resource
    private OneBotProperties oneBotProperties;
    @Resource
    private ObjectProvider<ClusterBotRuntime> clusterBotRuntimeProvider;

    private final ConcurrentHashMap<String, ManagedConnection> connections = new ConcurrentHashMap<>();
    private volatile boolean running;

    /** 启动OneBot WebSocket客户端。 */
    @Override
    public void start() {
        if (this.running) {
            return;
        }
        this.running = true;
        this.connections.values().forEach(ManagedConnection::start);
    }

    /** 停止OneBot WebSocket客户端。 */
    @Override
    public void stop() {
        stop(() -> {
        });
    }

    /**
     * 停止OneBot WebSocket客户端。
     *
     * @param callback 由当前流程调用的业务回调
     */
    @Override
    public void stop(Runnable callback) {
        this.running = false;
        this.connections.values().forEach(ManagedConnection::stop);
        callback.run();
    }

    /**
     * 启动或原子替换一个实例连接，旧连接会在新配置登记后停止。
     */
    public void startInstance(BotChannelInstanceRecord record) {
        lifecycleLock.lock();
        try {
            if (record.platform() != BotPlatform.ONEBOT) {
                throw new BusinessException(OneBotErrorCode.PLATFORM_MISMATCH);
            }
            this.validate(record);
            ManagedConnection replacement = new ManagedConnection(List.of(record));
            ManagedConnection previous = this.connections.put(record.instanceId(), replacement);
            if (ObjUtil.isNotNull(previous)) {
                previous.stop();
            }
            this.running = true;
            replacement.start();
        } finally {
            lifecycleLock.unlock();
        }
    }

    /**
     * 停止实例。
     *
     * @param instanceId 实例标识
     */
    public void stopInstance(String instanceId) {
        lifecycleLock.lock();
        try {
            ManagedConnection connection = this.connections.get(instanceId);
            if (ObjUtil.isNotNull(connection)) {
                connection.stop();
                this.connections.remove(instanceId, connection);
            }
        } finally {
            lifecycleLock.unlock();
        }
    }

    /**
     * 判断运行中是否成立。
     *
     * @return 运行中是否成立
     */
    @Override
    public boolean isRunning() {
        return this.running;
    }

    /**
     * 判断 Spring 是否应在上下文启动时自动启动该组件。
     *
     * @return 应随上下文自动启动时返回 true
     */
    @Override
    public boolean isAutoStartup() {
        return false;
    }

    /**
     * 返回 Spring 管理启动与停止顺序时使用的阶段值。
     *
     * @return {@code Phase}
     */
    @Override
    public int getPhase() {
        return Integer.MAX_VALUE - 100;
    }

    /** 销毁当前组件占用的底层资源。 */
    @PreDestroy
    void destroy() {
        stop();
    }

    /** 管理端只展示握手阶段与原因，不转发可能携带凭据的原始地址或响应头。 */
    static String describeHandshakeFailure(Throwable failure) {
        Throwable cause = NestedExceptionUtils.getMostSpecificCause(failure);
        return switch (cause) {
            case EOFException ignored -> "WebSocket 握手响应不完整，请检查正向 WS 监听、路径和代理";
            case ConnectException ignored -> "TCP 连接失败，请检查服务监听地址、端口映射和防火墙";
            case UnknownHostException ignored -> "无法解析 OneBot 主机名";
            case SSLException ignored -> "TLS 握手失败，请检查 wss 协议和证书";
            case SocketTimeoutException ignored -> "OneBot 连接超时";
            case TimeoutException ignored -> "OneBot 连接超时";
            default -> "WebSocket 握手失败，请检查协议、路径与鉴权配置（" + cause.getClass().getSimpleName() + "）";
        };
    }

    /** 一个实例仅保留一个定时重连任务和一份告警状态。 */
    private final class ManagedConnection {

        private final List<BotChannelInstanceRecord> instances;
        private final StandardWebSocketClient client;
        private final WebSocketHttpHeaders headers;
        private final URI uri;
        private final AtomicBoolean connected = new AtomicBoolean();
        private final AtomicBoolean connecting = new AtomicBoolean();
        private final Set<Long> configuredAccounts;
        private final Set<Long> knownAccounts = ConcurrentHashMap.newKeySet();
        private final BotChannelInstanceRecord primaryInstance;
        private final AtomicBoolean active = new AtomicBoolean();
        private final BooleanSupplier ownership;
        private volatile CompletableFuture<WebSocketSession> connectionFuture;
        private volatile WebSocketSession session;
        private ScheduledFuture<?> reconnectTask;
        private String lastWarning;
        private long lastWarningNanos;

        /**
         * 初始化受管的连接持有的状态与依赖。
         *
         * @param instances 实例集合
         */
        private ManagedConnection(List<BotChannelInstanceRecord> instances) {
            this.instances = List.copyOf(instances);
            this.primaryInstance = this.instances.getFirst();
            ClusterBotRuntime cluster = clusterBotRuntimeProvider.getObject();
            BooleanSupplier lease =
                cluster.guard(new BotChannelKey(primaryInstance.platform(), primaryInstance.botAccountId()));
            this.ownership = () -> active.get() && lease.getAsBoolean();
            this.client = new StandardWebSocketClient();
            this.client.setTaskExecutor(OneBotWebSocketClient.this.taskExecutor);
            this.headers = new WebSocketHttpHeaders();
            this.uri = URI.create(primaryInstance.connectionUrl());
            String token = primaryInstance.accessToken();
            if (CharSequenceUtil.isNotBlank(token)) {
                headers.set(HttpHeaders.AUTHORIZATION, token.startsWith("Bearer ") ? token : "Bearer " + token);
            }
            this.configuredAccounts = this.instances.stream().map(BotChannelInstanceRecord::botAccountId)
                .map(this::parseAccountId).collect(Collectors.toCollection(LinkedHashSet::new));
            this.knownAccounts.addAll(configuredAccounts);
        }

        /** 启动受管的连接。 */
        private void start() {
            if (!active.compareAndSet(false, true)) {
                return;
            }
            configuredAccounts
                .forEach(account -> OneBotWebSocketClient.this.botChannelRegistry.connecting(key(account)));
            connect();
            reconnectTask = OneBotWebSocketClient.this.threadPoolTaskScheduler.scheduleWithFixedDelay(this::connect,
                primaryInstance.reconnectInterval());
        }

        /** 处理{@code connect}相关状态。 */
        private void connect() {
            if (!running || !ownership.getAsBoolean() || connected.get() || !connecting.compareAndSet(false, true)) {
                return;
            }
            try {
                connectionFuture = client.execute(new ConnectionHandler(), headers, uri);
            } catch (RejectedExecutionException busy) {
                // 当前提交未开始握手，释放标志供下一次定时重连。
                connecting.set(false);
                return;
            }
            connectionFuture.whenComplete((connectedSession, error) -> {
                try {
                    if (!ownership.getAsBoolean()) {
                        closeQuietly(connectedSession);
                        return;
                    }
                    if (error != null) {
                        if (running) {
                            reportHandshakeFailure(error);
                        } else {
                            markKnown(StatusAction.DISCONNECTED);
                        }
                    } else if (connected.get()) {
                        lastWarning = null;
                        session = connectedSession;
                        log.info("OneBot WebSocket connected, instanceIds={}, configuredAccounts={}", instanceIds(),
                            configuredAccounts);
                    }
                } finally {
                    // 本次状态发布结束后再允许下一次握手，避免旧失败覆盖新连接。
                    connecting.set(false);
                }
            });
        }

        /** 首次失败、故障变化及持续失败每分钟各提示一次，成功后重新计时。 */
        private void reportHandshakeFailure(Throwable error) {
            String reason = describeHandshakeFailure(error);
            markKnown(StatusAction.FAILED, reason);
            long now = System.nanoTime();
            if (!reason.equals(lastWarning) || now - lastWarningNanos >= FAILURE_LOG_INTERVAL_NANOS) {
                lastWarning = reason;
                lastWarningNanos = now;
                log.warn("OneBot 连接失败，实例={}，原因={}，按 {} 秒间隔持续重试，可在机器人实例页停止", instanceIds(), reason,
                    primaryInstance.reconnectInterval().toSeconds());
            }
        }

        /** 停止受管的连接。 */
        private void stop() {
            active.set(false);
            if (ObjUtil.isNotNull(reconnectTask)) {
                reconnectTask.cancel(false);
                reconnectTask = null;
            }
            CompletableFuture<WebSocketSession> pendingConnection = connectionFuture;
            if (ObjUtil.isNotNull(pendingConnection) && !pendingConnection.isDone()) {
                pendingConnection.cancel(true);
            }
            WebSocketSession connectedSession = session;
            session = null;
            if (ObjUtil.isNotNull(connectedSession) && connectedSession.isOpen()) {
                try {
                    connectedSession.close(CloseStatus.NORMAL);
                } catch (IOException exception) {
                    log.debug("OneBot WebSocket close failed, instanceIds={}", instanceIds(), exception);
                }
            }
            connected.set(false);
            connecting.set(false);
            markKnown(StatusAction.DISCONNECTED);
        }

        /**
         * 关闭{@code Quietly}。
         *
         * @param connectedSession {@code connected}会话
         */
        private void closeQuietly(WebSocketSession connectedSession) {
            if (ObjUtil.isNull(connectedSession) || !connectedSession.isOpen()) {
                return;
            }
            try {
                connectedSession.close(CloseStatus.NORMAL);
            } catch (IOException exception) {
                log.debug("OneBot delayed WebSocket close failed, instanceIds={}", instanceIds(), exception);
            }
        }

        /**
         * 检查{@code accepts}是否满足条件。
         *
         * @param accountId 账号标识
         * @return 检查通过时返回 true
         */
        private boolean accepts(String accountId) {
            String normalizedAccountId = normalizeAccountId(accountId);
            return instances.stream().anyMatch(instance -> instance.botAccountId().equals(normalizedAccountId));
        }

        /**
         * 注册账号。
         *
         * @param accountId 账号标识
         */
        private void registerAccount(String accountId) {
            String normalizedAccountId = normalizeAccountId(accountId);
            long numericAccountId = parseAccountId(normalizedAccountId);
            knownAccounts.add(numericAccountId);
            BotChannelInstanceRecord owner =
                instances.stream().filter(instance -> instance.botAccountId().equals(normalizedAccountId)).findFirst()
                    .orElse(primaryInstance);
            BotChannelKey key = key(numericAccountId);
            botChannelRegistry.registerIfAbsent(owner.instanceId(), key, BotPlatform.ONEBOT.capabilities(), true);
            botChannelRegistry.connected(key);
        }

        /**
         * 处理{@code markKnown}相关状态。
         *
         * @param action 由当前流程调用的业务回调
         */
        private void markKnown(StatusAction action) {
            markKnown(action, null);
        }

        /**
         * 处理{@code markKnown}相关状态。
         *
         * @param action 由当前流程调用的业务回调
         * @param error 供管理端展示的错误摘要
         */
        private void markKnown(StatusAction action, String error) {
            for (long account : knownAccounts) {
                BotChannelKey key = key(account);
                switch (action) {
                    case CONNECTING -> botChannelRegistry.connecting(key);
                    case CONNECTED -> botChannelRegistry.connected(key);
                    case DISCONNECTED -> botChannelRegistry.disconnected(key);
                    case FAILED -> botChannelRegistry.failed(key, error);
                }
            }
        }

        /**
         * 返回实例标识集合。
         *
         * @return 实例标识集合文本
         */
        private String instanceIds() {
            return instances.stream().map(BotChannelInstanceRecord::instanceId).collect(Collectors.joining(","));
        }

        /**
         * 提供对象在相应命名空间下的键。
         *
         * @param account 账号
         * @return 对象在相应命名空间下的键
         */
        private BotChannelKey key(long account) {
            return new BotChannelKey(BotPlatform.ONEBOT, String.valueOf(account));
        }

        /**
         * 解析账号标识。
         *
         * @param accountId 账号标识
         * @return 解析账号标识
         */
        private long parseAccountId(String accountId) {
            try {
                long value = Long.parseLong(accountId);
                if (value <= 0L) {
                    throw new NumberFormatException("account id must be positive");
                }
                return value;
            } catch (NumberFormatException exception) {
                throw new BusinessException(OneBotErrorCode.SELF_ACCOUNT_INVALID, exception);
            }
        }

        /**
         * 规范化账号标识。
         *
         * @param accountId 账号标识
         * @return 对应的规范化账号标识
         */
        private String normalizeAccountId(String accountId) {
            if (CharSequenceUtil.isBlank(accountId)) {
                throw new BusinessException(OneBotErrorCode.SELF_ACCOUNT_MISSING);
            }
            return CharSequenceUtil.trim(accountId);
        }

        private final class ConnectionHandler extends WebSocketHandlerDecorator {

            private volatile WebSocketSession shiroSession;

            /** 初始化连接处理器持有的状态与依赖。 */
            private ConnectionHandler() {
                super(multiOneBotWebSocketClientHandler);
            }

            /**
             * 处理之后连接{@code Established}相关状态。
             *
             * @param webSocketSession WebSocket会话
             * @throws Exception 底层操作失败且无法在本层恢复
             */
            @Override
            public void afterConnectionEstablished(WebSocketSession webSocketSession) throws Exception {
                if (!ownership.getAsBoolean()) {
                    webSocketSession.close(CloseStatus.NORMAL);
                    return;
                }
                WebSocketSession concurrentSession = new ConcurrentWebSocketSessionDecorator(webSocketSession,
                    oneBotProperties.sendTimeLimitMillis(), oneBotProperties.getSendBufferSizeBytes());
                WebSocketSession serializedSession = new SerializedWebSocketSession(concurrentSession, ownership);
                this.shiroSession = serializedSession;
                super.afterConnectionEstablished(serializedSession);
                ManagedConnection.this.session = serializedSession;
                connected.set(true);
                markKnown(StatusAction.CONNECTED);
            }

            /**
             * 处理消息。
             *
             * @param session 会话
             * @param message 消息
             * @throws Exception 底层操作失败且无法在本层恢复
             */
            @Override
            public void handleMessage(WebSocketSession session, WebSocketMessage<?> message) throws Exception {
                if (!ownership.getAsBoolean()) {
                    session.close(CloseStatus.POLICY_VIOLATION);
                    return;
                }
                WebSocketSession concurrentSession = sessionForShiro(session);
                String actualAccount = messageAccountId(message);
                if (ObjUtil.isNotNull(actualAccount)) {
                    String normalizedAccount = normalizeAccountId(actualAccount);
                    parseAccountId(normalizedAccount);
                    if (!accepts(normalizedAccount)) {
                        rejectUnknownAccount(concurrentSession);
                        return;
                    }
                    registerAccount(normalizedAccount);
                    multiOneBotWebSocketClientHandler.trackAccount(concurrentSession,
                        parseAccountId(normalizedAccount));
                }
                super.handleMessage(concurrentSession, message);
            }

            /**
             * 处理之后连接{@code Closed}相关状态。
             *
             * @param session 会话
             * @param closeStatus {@code close}状态
             * @throws Exception 底层操作失败且无法在本层恢复
             */
            @Override
            public void afterConnectionClosed(WebSocketSession session, CloseStatus closeStatus) throws Exception {
                WebSocketSession concurrentSession = sessionForShiro(session);
                connected.set(false);
                if (ManagedConnection.this.session == concurrentSession) {
                    ManagedConnection.this.session = null;
                }
                if (active.get()) {
                    markKnown(StatusAction.DISCONNECTED);
                }
                try {
                    super.afterConnectionClosed(concurrentSession, closeStatus);
                } finally {
                    this.shiroSession = null;
                }
            }

            /**
             * 处理传输错误。
             *
             * @param session 会话
             * @param exception 触发本次处理的异常或失败原因
             * @throws Exception 底层操作失败且无法在本层恢复
             */
            @Override
            public void handleTransportError(WebSocketSession session, Throwable exception) throws Exception {
                connected.set(false);
                if (active.get()) {
                    markKnown(StatusAction.FAILED, exception.getMessage());
                }
                super.handleTransportError(sessionForShiro(session), exception);
            }

            /**
             * 返回会话针对Shiro。
             *
             * @param fallback 降级结果
             * @return WebSocket会话
             */
            private WebSocketSession sessionForShiro(WebSocketSession fallback) {
                WebSocketSession current = this.shiroSession;
                return ObjUtil.isNotNull(current) ? current : fallback;
            }

            /**
             * 返回消息账号标识。
             *
             * @param message 消息
             * @return 对应的消息账号标识
             */
            private String messageAccountId(WebSocketMessage<?> message) {
                if (!(message.getPayload() instanceof String payload)) {
                    return null;
                }
                if (!JsonUtils.isValid(payload)) {
                    throw new BusinessException(OneBotErrorCode.MESSAGE_JSON_INVALID);
                }
                try {
                    Object value = JsonObjectWrapper.parseObject(payload).get("self_id");
                    if (ObjUtil.isNull(value)) {
                        return null;
                    }
                    String accountId = CharSequenceUtil.trim(value.toString());
                    return CharSequenceUtil.isBlank(accountId) ? null : accountId;
                } catch (RuntimeException exception) {
                    throw new BusinessException(OneBotErrorCode.SELF_ACCOUNT_PARSE_FAILED, exception);
                }
            }

            /**
             * 拒绝未知账号。
             *
             * @param session 会话
             * @throws IOException 发生读取、写入或传输错误
             */
            private void rejectUnknownAccount(WebSocketSession session) throws IOException {
                BusinessException error = new BusinessException(OneBotErrorCode.ACCOUNT_NOT_AUTHORIZED);
                log.warn("OneBot account rejected, instanceIds={}", instanceIds(), error);
                session.close(CloseStatus.POLICY_VIOLATION);
            }
        }
    }

    /**
     * 校验OneBot WebSocket客户端。
     *
     * @param record 记录
     */
    private void validate(BotChannelInstanceRecord record) {
        if (ObjUtil.isNull(record)) {
            throw new BusinessException(OneBotErrorCode.INSTANCE_REQUIRED);
        }
        if (CharSequenceUtil.isBlank(record.instanceId())) {
            throw new BusinessException(OneBotErrorCode.INSTANCE_ID_REQUIRED);
        }
        if (CharSequenceUtil.isBlank(record.botAccountId())) {
            throw new BusinessException(OneBotErrorCode.INSTANCE_ACCOUNT_REQUIRED);
        }
        this.validateAccountId(record.botAccountId());
        if (CharSequenceUtil.isBlank(record.connectionUrl())) {
            throw new BusinessException(OneBotErrorCode.CONNECTION_URL_REQUIRED);
        }
        if (ObjUtil.isNull(record.reconnectInterval()) || record.reconnectInterval().isZero()
            || record.reconnectInterval().isNegative()) {
            throw new BusinessException(OneBotErrorCode.RECONNECT_INTERVAL_INVALID);
        }
    }

    /**
     * 校验账号标识。
     *
     * @param accountId 账号标识
     */
    private void validateAccountId(String accountId) {
        try {
            long value = Long.parseLong(ObjUtil.isNull(accountId) ? "" : CharSequenceUtil.trim(accountId));
            if (value <= 0L) {
                throw new NumberFormatException("account id must be positive");
            }
        } catch (NumberFormatException exception) {
            throw new BusinessException(OneBotErrorCode.INSTANCE_ACCOUNT_INVALID, exception);
        }
    }
}
