package com.nnm.bot.qqsdk.gateway;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.nnm.bot.qqsdk.api.QqOfficialTokenClient;
import com.nnm.bot.qqsdk.api.QqOfficialException;
import com.nnm.bot.qqsdk.config.QqOfficialGatewayOptions;
import com.nnm.bot.qqsdk.constant.QqOfficialErrorCode;
import com.nnm.bot.qqsdk.gateway.dto.QqOfficialGatewayEventDTO;
import com.nnm.bot.qqsdk.gateway.dto.QqOfficialGatewayFrameDTO;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.WebSocket;
import java.time.Duration;
import java.time.Instant;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.Executor;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;
import lombok.extern.slf4j.Slf4j;

/** 单个 QQ Gateway 的握手、心跳、恢复及事件分发。 */
@Slf4j
public final class QqOfficialGatewaySession implements WebSocket.Listener, AutoCloseable {
    private static final int DISPATCH = 0;
    private static final int RECONNECT = 7;
    private static final int INVALID_SESSION = 9;
    private static final int HELLO = 10;
    private static final int HEARTBEAT_ACK = 11;

    // 连接状态和分片缓冲分别互斥；同时加锁时始终先连接锁、再分片锁。
    private final ReentrantLock connectionLock = new ReentrantLock();
    private final ReentrantLock incomingLock = new ReentrantLock();

    private final QqOfficialTokenClient qqOfficialTokenClient;
    private final HttpClient webSocketClient;
    private final BooleanSupplier ownership;
    private final AtomicBoolean connecting = new AtomicBoolean();
    private final AtomicBoolean active = new AtomicBoolean();
    private final AtomicBoolean awaitingHeartbeatAck = new AtomicBoolean();
    private final StringBuilder incoming = new StringBuilder();

    private volatile WebSocket webSocket;
    private volatile long generation;
    private volatile boolean closed;
    private CompletableFuture<WebSocket> pendingHandshake;
    private String handshakeToken;
    private volatile ScheduledFuture<?> heartbeat;
    private volatile ScheduledFuture<?> reconnect;
    private volatile ScheduledFuture<?> readyTimeout;
    private volatile String sessionId;
    private volatile Integer sequence;
    private boolean ready;

    private final Supplier<String> gatewayUrl;
    private final ObjectMapper objectMapper;
    private final QqOfficialGatewayTimers scheduler;
    private final Executor connectionExecutor;
    private final Executor dispatchExecutor;
    private final QqOfficialGatewayOptions options;
    private final QqOfficialGatewayListener qqOfficialGatewayListener;

    /**
     * 创建一个可启停的 QQ Gateway 会话。调用方管理注入的调度器与建连执行器。
     *
     * @param qqOfficialTokenClient 当前机器人令牌客户端
     * @param gatewayUrl 发现或读取 Gateway 地址的函数
     * @param objectMapper Gateway JSON 编解码器
     * @param scheduler 定时器，承担心跳、超时和重连触发
     * @param connectionExecutor 有界建连执行器
     * @param dispatchExecutor 有界入站事件执行器
     * @param options 订阅、分片、超时和载荷上限
     * @param ownership 外部连接租约检查，单机可传始终为真的函数
     * @param qqOfficialGatewayListener 事件和状态监听器
     */
    public QqOfficialGatewaySession(QqOfficialTokenClient qqOfficialTokenClient, Supplier<String> gatewayUrl,
        ObjectMapper objectMapper, QqOfficialGatewayTimers scheduler, Executor connectionExecutor,
        Executor dispatchExecutor, QqOfficialGatewayOptions options, BooleanSupplier ownership,
        QqOfficialGatewayListener qqOfficialGatewayListener) {
        this.qqOfficialTokenClient = Objects.requireNonNull(qqOfficialTokenClient);
        this.gatewayUrl = Objects.requireNonNull(gatewayUrl);
        this.objectMapper = Objects.requireNonNull(objectMapper);
        this.scheduler = Objects.requireNonNull(scheduler);
        this.connectionExecutor = Objects.requireNonNull(connectionExecutor);
        this.dispatchExecutor = Objects.requireNonNull(dispatchExecutor);
        this.options = Objects.requireNonNull(options);
        this.ownership = Objects.requireNonNull(ownership);
        this.qqOfficialGatewayListener = Objects.requireNonNull(qqOfficialGatewayListener);
        this.webSocketClient = HttpClient.newBuilder().connectTimeout(options.connectTimeout()).build();
    }

    /** 将握手提交到独立建连执行器。 */
    public void start() {
        connectionLock.lock();
        long expected;
        try {
            if (closed)
                throw new IllegalStateException("QQ Gateway 会话已关闭");
            if (!active.compareAndSet(false, true))
                return;
            expected = ++generation;
        } finally {
            connectionLock.unlock();
        }
        submitConnect(expected);
    }

    /** 返回当前会话是否仍允许调用方使用连接。 */
    public boolean isActive() {
        return active.get();
    }

    /** 停止会话及其协议计时器，释放 WebSocket。 */
    public void stop() {
        connectionLock.lock();
        try {
            active.set(false);
            generation++;
            connecting.set(false);
            handshakeToken = null;
            CompletableFuture<WebSocket> handshake = pendingHandshake;
            pendingHandshake = null;
            if (handshake != null)
                handshake.cancel(true);
            cancel(reconnect);
            cancel(heartbeat);
            cancel(readyTimeout);
            ready = false;
            WebSocket socket = webSocket;
            webSocket = null;
            if (Objects.nonNull(socket)) {
                socket.abort();
            }
            incomingLock.lock();
            try {
                incoming.setLength(0);
            } finally {
                incomingLock.unlock();
            }
            qqOfficialGatewayListener.onDisconnected();
        } finally {
            connectionLock.unlock();
        }
    }

    /** 关闭QQ 官方网关会话并停止关联的执行器。 */
    @Override
    public void close() {
        connectionLock.lock();
        try {
            if (closed)
                return;
            closed = true;
            stop();
        } finally {
            connectionLock.unlock();
            webSocketClient.shutdownNow();
        }
    }

    /**
     * 处理底层连接建立回调，并推进该连接的握手。
     *
     * @param socket 套接字
     */
    @Override
    public void onOpen(WebSocket socket) {
        connectionLock.lock();
        try {
            if (!active.get() || !ownership.getAsBoolean() || webSocket != null) {
                connecting.set(false);
                socket.abort();
                return;
            }
            webSocket = socket;
            ready = false;
            connecting.set(false);
            socket.request(1);
            readyTimeout = scheduler.once().schedule(() -> checkReadyTimeout(socket),
                Instant.now().plus(options.connectTimeout()));
        } finally {
            connectionLock.unlock();
        }
    }

    /**
     * 检查当前网关连接代次是否在期限内进入就绪状态。
     *
     * @param socket 套接字
     */
    private void checkReadyTimeout(WebSocket socket) {
        connectionLock.lock();
        try {
            if (ready || !accepts(socket))
                return;
            failAndReconnect(socket, new QqOfficialException(QqOfficialErrorCode.GATEWAY_READY_TIMEOUT));
        } finally {
            connectionLock.unlock();
        }
    }

    /**
     * 接收 WebSocket 文本帧，并传给当前会话的消息处理链。
     *
     * @param socket 套接字
     * @param charSequence {@code char}序号
     * @param last 末尾
     * @return 匹配或构造出的结果，无法取得时返回 null
     */
    @Override
    public CompletionStage<?> onText(WebSocket socket, CharSequence charSequence, boolean last) {
        // 不在分片锁内查询租约或停止连接，保持连接锁 -> 分片锁的顺序。
        if (!accepts(socket))
            return null;
        // JDK WebSocket 可能分片回调；只有收到最后一片后才能解析完整 JSON。
        String payload = null;
        boolean tooLarge = false;
        incomingLock.lock();
        try {
            if (socket != webSocket) {
                socket.abort();
                return null;
            }
            if (charSequence.length() > options.maxPayloadChars() - incoming.length()) {
                incoming.setLength(0);
                tooLarge = true;
            } else {
                incoming.append(charSequence);
                if (last) {
                    payload = incoming.toString();
                    incoming.setLength(0);
                }
            }
        } finally {
            incomingLock.unlock();
        }
        // 不在分片锁内处理协议；重连和停止按连接锁 -> 分片锁的单一顺序清理。
        if (tooLarge) {
            failAndReconnect(socket, new QqOfficialException(QqOfficialErrorCode.GATEWAY_FRAME_TOO_LARGE));
            return null;
        }
        if (payload != null) {
            handlePayload(socket, payload);
        }
        if (socket == webSocket)
            socket.request(1);
        return null;
    }

    /**
     * 判断回调是否属于当前仍有效的 WebSocket 连接。
     *
     * @param socket 套接字
     * @return 回调是否属于当前仍有效的 WebSocket 连接
     */
    private boolean accepts(WebSocket socket) {
        if (socket != webSocket) {
            log.debug("忽略已替换的 QQ Gateway 连接");
            socket.abort();
            return false;
        }
        if (active.get() && ownership.getAsBoolean())
            return true;
        connectionLock.lock();
        try {
            if (socket == webSocket) {
                // abort() 不保证触发 onClose，必须在此清理心跳和本地连接状态。
                log.warn("QQ Gateway 已失去连接所有权，关闭当前会话");
                stop();
            } else {
                socket.abort();
            }
        } finally {
            connectionLock.unlock();
        }
        return false;
    }

    /**
     * 处理底层连接关闭回调，更新当前会话的状态。
     *
     * @param socket 套接字
     * @param statusCode 状态码
     * @param reason 原因
     * @return 匹配或构造出的结果，无法取得时返回 null
     */
    @Override
    public CompletionStage<?> onClose(WebSocket socket, int statusCode, String reason) {
        connectionLock.lock();
        try {
            if (socket != webSocket)
                return null;
            connecting.set(false);
            cancel(heartbeat);
            cancel(readyTimeout);
            ready = false;
            if (webSocket == socket) {
                webSocket = null;
            }
            if (active.get()) {
                qqOfficialGatewayListener.onDisconnected();
            }
            if (active.get()) {
                scheduleReconnect();
            }
            log.warn("QQ Gateway 已关闭，状态={}", statusCode);
            return null;
        } finally {
            connectionLock.unlock();
        }
    }

    /**
     * 处理底层连接异常回调，记录失败并更新会话状态。
     *
     * @param socket 套接字
     * @param error 触发本次处理的异常或失败原因
     */
    @Override
    public void onError(WebSocket socket, Throwable error) {
        connectionLock.lock();
        try {
            if (!active.get() || socket != webSocket) {
                return;
            }
            qqOfficialGatewayListener.onFailure(error);
            log.warn("QQ Gateway 连接失败", error);
            if (active.get()) {
                socket.abort();
                scheduleReconnectIfCurrent(socket);
            }
        } finally {
            connectionLock.unlock();
        }
    }

    /**
     * 提交{@code Connect}。
     *
     * @param expected 预期
     */
    private void submitConnect(long expected) {
        try {
            connectionExecutor.execute(() -> connect(expected));
        } catch (RejectedExecutionException failure) {
            connectionFailed(expected, failure);
        }
    }

    /**
     * 处理{@code connect}相关状态。
     *
     * @param expected 预期
     */
    private void connect(long expected) {
        connectionLock.lock();
        try {
            if (!current(expected) || webSocket != null || !connecting.compareAndSet(false, true))
                return;
            qqOfficialGatewayListener.onConnecting();
        } finally {
            connectionLock.unlock();
        }
        try {
            String token = qqOfficialTokenClient.getAccessToken();
            URI uri = URI.create(gatewayUrl.get());
            connectionLock.lock();
            try {
                if (!current(expected))
                    return;
                // 握手前准备令牌，HELLO 回调无需进行 HTTP 刷新或等待令牌锁。
                handshakeToken = token;
                pendingHandshake = webSocketClient.newWebSocketBuilder().buildAsync(uri, new Handshake(expected));
                pendingHandshake.whenComplete((socket, failure) -> {
                    if (failure != null)
                        connectionFailed(expected, failure);
                });
            } finally {
                connectionLock.unlock();
            }
        } catch (RuntimeException failure) {
            connectionFailed(expected, failure);
        }
    }

    /**
     * 检查当前是否满足条件。
     *
     * @param expected 预期
     * @return 检查通过时返回 true
     */
    private boolean current(long expected) {
        return active.get() && generation == expected && ownership.getAsBoolean();
    }

    /**
     * 记录建连失败并判断是否需要重试。
     *
     * @param expected 预期
     * @param failure 触发本次处理的异常或失败原因
     */
    private void connectionFailed(long expected, Throwable failure) {
        connectionLock.lock();
        try {
            if (!current(expected))
                return;
            connecting.set(false);
            qqOfficialGatewayListener.onFailure(failure);
            log.warn("QQ Gateway 握手失败", failure);
            scheduleReconnect();
        } finally {
            connectionLock.unlock();
        }
    }

    /** 握手回调仍可能在 stop 后到达，代次防止旧握手接管重新启动的会话。 */
    private final class Handshake implements WebSocket.Listener {
        private final long expected;

        /**
         * 初始化QQ 官方网关会话握手持有的状态与依赖。
         *
         * @param expected 预期
         */
        private Handshake(long expected) {
            this.expected = expected;
        }

        /**
         * 处理底层连接建立回调，并推进该连接的握手。
         *
         * @param socket 套接字
         */
        @Override
        public void onOpen(WebSocket socket) {
            connectionLock.lock();
            try {
                if (current(expected))
                    QqOfficialGatewaySession.this.onOpen(socket);
                else
                    socket.abort();
            } finally {
                connectionLock.unlock();
            }
        }

        /**
         * 把握手监听器收到的 WebSocket 文本片段交给对应会话。
         *
         * @param socket 套接字
         * @param data 业务输入中的{@code Char}序号
         * @param last 末尾
         * @return {@code Completion}阶段
         */
        @Override
        public CompletionStage<?> onText(WebSocket socket, CharSequence data, boolean last) {
            return QqOfficialGatewaySession.this.onText(socket, data, last);
        }

        /**
         * 处理底层连接关闭回调，更新当前会话的状态。
         *
         * @param socket 套接字
         * @param statusCode 状态码
         * @param reason 原因
         * @return {@code Completion}阶段
         */
        @Override
        public CompletionStage<?> onClose(WebSocket socket, int statusCode, String reason) {
            return QqOfficialGatewaySession.this.onClose(socket, statusCode, reason);
        }

        /**
         * 处理底层连接异常回调，记录失败并更新会话状态。
         *
         * @param socket 套接字
         * @param error 触发本次处理的异常或失败原因
         */
        @Override
        public void onError(WebSocket socket, Throwable error) {
            QqOfficialGatewaySession.this.onError(socket, error);
        }
    }

    /**
     * 处理载荷。
     *
     * @param socket 套接字
     * @param payload 载荷
     */
    private void handlePayload(WebSocket socket, String payload) {
        if (!accepts(socket))
            return;
        boolean protocolHandled = false;
        try {
            QqOfficialGatewayFrameDTO root = QqOfficialGatewayCodec.frame(objectMapper, payload);
            int op = root.op() == null ? -1 : root.op();
            Object data = root.data();
            String eventType = root.t() == null ? "" : root.t();
            connectionLock.lock();
            try {
                if (!accepts(socket))
                    return;
                if (root.s() != null)
                    sequence = root.s();
                switch (op) {
                    case HELLO -> handleHello(socket, QqOfficialGatewayCodec.event(objectMapper, data));
                    case DISPATCH -> {
                        if ("READY".equals(eventType)) {
                            sessionId = QqOfficialGatewayCodec.event(objectMapper, data).sessionId();
                        }
                        if ("READY".equals(eventType) || "RESUMED".equals(eventType)) {
                            ready = true;
                            cancel(readyTimeout);
                            qqOfficialGatewayListener.onReady();
                        }
                    }
                    case HEARTBEAT_ACK -> awaitingHeartbeatAck.set(false);
                    case RECONNECT -> scheduleReconnect();
                    case INVALID_SESSION -> {
                        if (!Boolean.TRUE.equals(data)) {
                            sessionId = null;
                            sequence = null;
                            qqOfficialTokenClient.clear();
                        }
                        scheduleReconnect();
                    }
                    default -> {
                    }
                }
            } finally {
                connectionLock.unlock();
            }
            protocolHandled = true;
            if (op == DISPATCH && !"READY".equals(eventType) && !"RESUMED".equals(eventType)) {
                submitDispatch(socket, root, System.currentTimeMillis());
            }
        } catch (Exception exception) {
            connectionLock.lock();
            try {
                if (!accepts(socket))
                    return;
                // 业务/辅助事件拒绝不代表连接协议失败，不能污染心跳与在线状态。
                if (!protocolHandled)
                    qqOfficialGatewayListener.onFailure(exception);
            } finally {
                connectionLock.unlock();
            }
            log.warn("QQ Gateway 载荷分发失败", exception);
        }
    }

    /**
     * 把已解码的业务事件交给有界执行器。
     *
     * @param socket 套接字
     * @param frame 帧
     * @param receivedAt 接收时间时间
     */
    private void submitDispatch(WebSocket socket, QqOfficialGatewayFrameDTO frame, long receivedAt) {
        try {
            dispatchExecutor.execute(() -> {
                if (!accepts(socket)) {
                    return;
                }
                try {
                    qqOfficialGatewayListener.onDispatch(frame, receivedAt,
                        () -> socket == webSocket && active.get() && ownership.getAsBoolean());
                } catch (Exception failure) {
                    log.warn("QQ Gateway 入站事件处理失败，事件={}", frame.t(), failure);
                }
            });
        } catch (RejectedExecutionException failure) {
            qqOfficialGatewayListener.onDispatchRejected(frame.t(), failure);
        }
    }

    /**
     * 处理网关 HELLO 并建立该连接代次的心跳。
     *
     * @param socket 套接字
     * @param qqOfficialGatewayEvent QQ 官方网关事件
     */
    private void handleHello(WebSocket socket, QqOfficialGatewayEventDTO qqOfficialGatewayEvent) {
        long interval =
            Math.max(1000L, qqOfficialGatewayEvent == null || qqOfficialGatewayEvent.heartbeatInterval() == null
                ? 45000L : qqOfficialGatewayEvent.heartbeatInterval());
        String token = handshakeToken;
        if (token == null)
            throw new QqOfficialException(QqOfficialErrorCode.TOKEN_MISSING);
        String payload = (sessionId != null && !sessionId.isBlank()) && Objects.nonNull(sequence)
            ? QqOfficialGatewayPayloads.resume(objectMapper, token, sessionId, sequence) : QqOfficialGatewayPayloads
                .identify(objectMapper, token, options.intents(), options.shardIndex(), options.shardCount());
        if (!accepts(socket))
            return;
        cancel(heartbeat);
        awaitingHeartbeatAck.set(false);
        // JDK WebSocket 不允许同时存在多个未完成的文本发送。
        socket.sendText(payload, true).whenComplete((ignored, failure) -> {
            connectionLock.lock();
            try {
                if (!accepts(socket))
                    return;
                if (failure != null) {
                    failAndReconnect(socket, failure);
                    return;
                }
                heartbeat = scheduler.periodic().schedule(() -> sendHeartbeat(socket), Duration.ofMillis(interval));
            } finally {
                connectionLock.unlock();
            }
        });
    }

    /**
     * 已鉴权的网关连接按服务端周期发送心跳，握手期间的调度不占用 ACK 等待状态。
     *
     * @param socket 套接字
     */
    private void sendHeartbeat(WebSocket socket) {
        connectionLock.lock();
        try {
            if (!accepts(socket) || !ready)
                return;
            if (!awaitingHeartbeatAck.compareAndSet(false, true)) {
                log.warn("QQ Gateway 心跳应答超时，正在重连");
                qqOfficialGatewayListener
                    .onFailure(new QqOfficialException(QqOfficialErrorCode.GATEWAY_HEARTBEAT_TIMEOUT));
                scheduleReconnect();
                return;
            }
            if (!socket.isOutputClosed() && !socket.isInputClosed()) {
                socket.sendText(QqOfficialGatewayPayloads.heartbeat(objectMapper, sequence), true)
                    .whenComplete((ignored, failure) -> {
                        if (failure != null)
                            failAndReconnect(socket, failure);
                    });
            }
        } finally {
            connectionLock.unlock();
        }
    }

    /**
     * 结束失效连接，并根据会话状态安排重连。
     *
     * @param socket 套接字
     * @param failure 触发本次处理的异常或失败原因
     */
    private void failAndReconnect(WebSocket socket, Throwable failure) {
        connectionLock.lock();
        try {
            if (!accepts(socket))
                return;
            qqOfficialGatewayListener.onFailure(failure);
            scheduleReconnectIfCurrent(socket);
        } finally {
            connectionLock.unlock();
        }
    }

    /**
     * 按退避策略安排本会话的下一次连接。
     *
     * @param expected 预期
     */
    private void scheduleReconnectIfCurrent(WebSocket expected) {
        connectionLock.lock();
        try {
            if (expected == webSocket) {
                scheduleReconnect();
            }
        } finally {
            connectionLock.unlock();
        }
    }

    /** 按退避策略安排本会话的下一次连接。 */
    private void scheduleReconnect() {
        connectionLock.lock();
        try {
            if (!active.get() || !ownership.getAsBoolean()) {
                return;
            }
            WebSocket socket = webSocket;
            webSocket = null;
            ready = false;
            cancel(heartbeat);
            cancel(readyTimeout);
            if (socket != null)
                socket.abort();
            qqOfficialGatewayListener.onDisconnected();
            incomingLock.lock();
            try {
                incoming.setLength(0);
            } finally {
                incomingLock.unlock();
            }
            cancel(reconnect);
            long expected = generation;
            reconnect =
                scheduler.once().schedule(() -> submitConnect(expected), Instant.now().plus(options.reconnectDelay()));
        } finally {
            connectionLock.unlock();
        }
    }

    /**
     * 处理取消相关状态。
     *
     * @param future {@code future}
     */
    private static void cancel(ScheduledFuture<?> future) {
        if (Objects.nonNull(future)) {
            future.cancel(false);
        }
    }

}
