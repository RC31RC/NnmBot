package com.nnm.bot.core.qqofficial.gateway;

import com.nnm.bot.core.group.cache.GroupMessageEchoGuard;
import cn.hutool.core.text.CharSequenceUtil;
import cn.hutool.core.util.ObjUtil;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.nnm.bot.common.config.http.HttpClientProperties;
import com.nnm.bot.common.http.NnmRestClientFactory;
import com.nnm.bot.core.channel.constant.BotPlatform;
import com.nnm.bot.core.channel.model.BotChannelInstanceRecord;
import com.nnm.bot.core.channel.model.BotChannelKey;
import com.nnm.bot.core.channel.port.BotChannelConnector;
import com.nnm.bot.core.channel.registry.BotChannelRegistry;
import com.nnm.bot.core.channel.runtime.ClusterBotRuntime;
import com.nnm.bot.core.messaging.model.BotMessageContext;
import com.nnm.bot.core.messaging.model.BotMessagePart.Text;
import com.nnm.bot.core.messaging.model.BotMessageSendPermit;
import com.nnm.bot.core.messaging.model.PreparedBotMessage;
import com.nnm.bot.core.plugin.execution.CommandIngressService;
import com.nnm.bot.core.qqofficial.api.QqOfficialApiClient;
import com.nnm.bot.core.qqofficial.api.QqOfficialBusinessException;
import com.nnm.bot.core.qqofficial.api.QqOfficialMediaCache;
import com.nnm.bot.core.qqofficial.config.QqMediaUploadProperties;
import com.nnm.bot.core.qqofficial.message.context.QqOfficialCommandInteraction;
import com.nnm.bot.core.qqofficial.message.inbound.QqOfficialGroupActivation;
import com.nnm.bot.core.qqofficial.message.inbound.QqOfficialMessageContextFactory;
import com.nnm.bot.core.qqofficial.message.outbound.QqOfficialMessageSender;
import com.nnm.bot.qqsdk.api.QqOfficialHttpExchange;
import com.nnm.bot.qqsdk.api.QqOfficialSpringTransport;
import com.nnm.bot.qqsdk.api.QqOfficialTokenClient;
import com.nnm.bot.qqsdk.api.QqOfficialTransport;
import com.nnm.bot.qqsdk.config.QqOfficialConnection;
import com.nnm.bot.qqsdk.config.QqOfficialGatewayOptions;
import com.nnm.bot.qqsdk.config.QqOfficialGatewayProperties;
import com.nnm.bot.qqsdk.config.QqOfficialRequestPolicy;
import com.nnm.bot.qqsdk.constant.QqOfficialErrorCode;
import com.nnm.bot.qqsdk.constant.QqOfficialGatewayEventType;
import com.nnm.bot.qqsdk.gateway.QqOfficialGatewayCodec;
import com.nnm.bot.qqsdk.gateway.QqOfficialGatewayExecutor;
import com.nnm.bot.qqsdk.gateway.QqOfficialGatewayListener;
import com.nnm.bot.qqsdk.gateway.QqOfficialGatewaySession;
import com.nnm.bot.qqsdk.gateway.QqOfficialGatewayTimers;
import com.nnm.bot.qqsdk.gateway.dto.QqOfficialEventPayloadDTO.InteractionDTO;
import com.nnm.bot.qqsdk.gateway.dto.QqOfficialGatewayEventDTO;
import com.nnm.bot.qqsdk.gateway.dto.QqOfficialGatewayFrameDTO;
import io.micrometer.core.instrument.MeterRegistry;
import jakarta.annotation.PreDestroy;
import jakarta.annotation.Resource;
import java.net.URI;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executor;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.BooleanSupplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.SmartLifecycle;
import org.springframework.core.task.AsyncTaskExecutor;
import org.springframework.http.client.ClientHttpRequestFactory;
import org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler;
import org.springframework.stereotype.Component;

/**
 * 管理所有 QQ 官方机器人实例的 Gateway 连接及其配套 API 客户端。
 *
 * <p>
 * 该类装配 SDK 会话、转发连接状态，并将 QQ 事件适配为 NnmBot 的命令或辅助任务。
 * </p>
 */
@Slf4j
@Component
public class QqOfficialGatewayClient implements SmartLifecycle, BotChannelConnector {
    /** 在渠道边界拦截同群机器人回送，避免再次进入命令链。 */
    @Resource
    private GroupMessageEchoGuard groupMessageEchoGuard;

    private static final Pattern GROUP_ACTIVATION = Pattern.compile("激活\\s+([1-9][0-9]{0,18})");

    private final ReentrantLock lifecycleLock = new ReentrantLock();

    /**
     * 提供该实现适用的机器人渠道平台。
     *
     * @return 该实现适用的机器人渠道平台
     */
    @Override
    public BotPlatform platform() {
        return BotPlatform.QQ_OFFICIAL;
    }

    /** 为 SDK 的签名素材 PUT 提供应用级 TLS、代理和传输超时。 */
    @Resource
    private ClientHttpRequestFactory clientHttpRequestFactory;
    /** 为每个机器人创建保留 HTTP 状态的官方 JSON API 代理。 */
    @Resource
    private NnmRestClientFactory nnmRestClientFactory;
    /** 提供官方 API 共用的响应上限、读取超时与 GET 重试策略。 */
    @Resource
    private HttpClientProperties httpClientProperties;
    /** 按机器人和目标会话复用仍有效的 QQ 素材引用。 */
    @Resource
    private QqOfficialMediaCache qqOfficialMediaCache;
    /** 可选的上传、限流和创建耗时指标。 */
    @Autowired(required = false)
    private MeterRegistry meterRegistry;
    /** 约束共享分片池及每次上传批次的并行度。 */
    @Resource
    private QqMediaUploadProperties qqMediaUploadProperties;
    /** 配置 Gateway 完整载荷上限和入站执行器预算。 */
    @Resource
    private QqOfficialGatewayProperties qqOfficialGatewayProperties;
    /** 多账号共享的分片上传和确认工作池。 */
    @Resource(name = "qqMediaPartExecutor")
    private Executor mediaPartExecutor;
    /** 解码 Gateway 事件和官方接口响应。 */
    @Resource
    private ObjectMapper objectMapper;
    /** 延迟取得通用命令入口，避免与回复渠道建立启动循环。 */
    @Resource
    private ObjectProvider<CommandIngressService> commandIngressServiceProvider;
    /** 承接 SDK 的业务事件回调，与 WebSocket 协议线程隔离。 */
    @Resource(name = "qqOfficialInboundExecutor")
    private QqOfficialGatewayExecutor inboundExecutor;
    /** 单独承担获取令牌和建立连接等可能阻塞的操作。 */
    @Resource(name = "webSocketConnectExecutor")
    private AsyncTaskExecutor connectionExecutor;
    /** 触发 QQ 会话的心跳、握手超时与重连。 */
    @Resource(name = "scheduledExecutor")
    private ThreadPoolTaskScheduler threadPoolTaskScheduler;
    /** 将 SDK 会话结果同步为应用渠道状态。 */
    @Resource
    private BotChannelRegistry botChannelRegistry;
    /** 为单个 QQ 账号取得当前进程的连接租约检查。 */
    @Resource
    private ObjectProvider<ClusterBotRuntime> clusterBotRuntimeProvider;
    /** 接收渠道适配层截获的群激活请求。 */
    @Resource
    private ObjectProvider<QqOfficialGroupActivation> qqOfficialGroupActivationProvider;
    /** 在原 QQ 会话回送群激活结果。 */
    @Resource
    private ObjectProvider<QqOfficialMessageSender> qqOfficialMessageSenderProvider;
    private final ConcurrentHashMap<String, OfficialConnection> connections = new ConcurrentHashMap<>();
    private volatile boolean running;

    /**
     * 返回API客户端。
     *
     * @param botAccountId 机器人账号标识
     * @return QQ 官方API客户端
     */
    public QqOfficialApiClient apiClient(String botAccountId) {
        return this.connections.values().stream()
            .filter(connection -> connection.record.botAccountId().equals(botAccountId)).findFirst()
            .map(connection -> connection.apiClient)
            .orElseThrow(() -> new QqOfficialBusinessException(QqOfficialErrorCode.GATEWAY_CHANNEL_NOT_REGISTERED));
    }

    /** 启动QQ 官方网关客户端。 */
    @Override
    public void start() {
        if (this.running) {
            return;
        }
        this.running = true;
        this.connections.values().forEach(connection -> connection.session.start());
    }

    /** 停止QQ 官方网关客户端。 */
    @Override
    public void stop() {
        stop(() -> {
        });
    }

    /**
     * 停止QQ 官方网关客户端。
     *
     * @param callback 由当前流程调用的业务回调
     */
    @Override
    public void stop(Runnable callback) {
        this.running = false;
        this.connections.values().forEach(connection -> connection.session.stop());
        callback.run();
    }

    /** 销毁当前组件占用的底层资源。 */
    @PreDestroy
    void destroy() {
        stop();
        connections.values().forEach(connection -> connection.session.close());
        connections.clear();
    }

    /**
     * 启动实例。
     *
     * @param record 记录
     */
    public void startInstance(BotChannelInstanceRecord record) {
        lifecycleLock.lock();
        try {
            if (record.platform() != BotPlatform.QQ_OFFICIAL) {
                throw new QqOfficialBusinessException(QqOfficialErrorCode.GATEWAY_PLATFORM_MISMATCH);
            }
            this.validate(record);
            OfficialConnection replacement = new OfficialConnection(record);
            OfficialConnection previous = this.connections.put(record.instanceId(), replacement);
            if (ObjUtil.isNotNull(previous)) {
                previous.session.close();
            }
            this.running = true;
            replacement.session.start();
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
            OfficialConnection connection = this.connections.get(instanceId);
            if (ObjUtil.isNotNull(connection)) {
                connection.session.close();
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
        return Integer.MAX_VALUE;
    }

    private final class OfficialConnection implements QqOfficialGatewayListener {
        private final BotChannelInstanceRecord record;
        private final QqOfficialApiClient apiClient;
        private final QqOfficialGatewaySession session;

        /**
         * 初始化官方连接持有的状态与依赖。
         *
         * @param record 记录
         */
        private OfficialConnection(BotChannelInstanceRecord record) {
            this.record = record;
            BotChannelKey key = new BotChannelKey(platform(), record.botAccountId());
            BooleanSupplier lease = clusterBotRuntimeProvider.getObject().guard(key);
            QqOfficialConnection connection = new QqOfficialConnection(record.appId(), record.clientSecret(),
                record.tokenUrl(), record.apiBaseUrl(), record.gatewayUrl());
            QqOfficialHttpExchange exchange =
                nnmRestClientFactory.createClientWithResponseLimit(URI.create(record.apiBaseUrl()),
                    QqOfficialHttpExchange.class, httpClientProperties.getMaxResponseBodyBytes());
            QqOfficialRequestPolicy requestPolicy = new QqOfficialRequestPolicy(httpClientProperties.getReadTimeout(),
                Math.toIntExact(Math.min(Integer.MAX_VALUE - 1L, httpClientProperties.getMaxResponseBodyBytes())),
                httpClientProperties.getMaxAttempts(), httpClientProperties.getRetryBackoff(),
                httpClientProperties.getRetryMaxBackoff());
            QqOfficialTransport qqOfficialTransport =
                new QqOfficialSpringTransport(exchange, clientHttpRequestFactory, objectMapper, requestPolicy);
            QqOfficialTokenClient tokens = new QqOfficialTokenClient(qqOfficialTransport, connection);
            // API 请求与 Gateway 共享实例租约，SDK 负责单条连接的协议状态。
            this.apiClient = new QqOfficialApiClient(qqOfficialTransport, tokens, connection,
                () -> sessionActive() && lease.getAsBoolean(), qqOfficialMediaCache, mediaPartExecutor,
                qqMediaUploadProperties.partWorkers(), meterRegistry);
            QqOfficialGatewayOptions qqOfficialGatewayOptions =
                new QqOfficialGatewayOptions(record.gatewayConnectTimeout(), record.reconnectDelay(),
                    record.intents() | QqOfficialGatewayEventType.INTERACTION_CREATE.intent(), 0, 1,
                    qqOfficialGatewayProperties.maxPayloadChars());
            this.session = new QqOfficialGatewaySession(tokens, apiClient::gatewayUrl, objectMapper,
                new QqOfficialGatewayTimers(threadPoolTaskScheduler::schedule,
                    threadPoolTaskScheduler::scheduleAtFixedRate),
                connectionExecutor, inboundExecutor, qqOfficialGatewayOptions, lease, this);
        }

        /**
         * 检查会话有效是否满足条件。
         *
         * @return 检查通过时返回 true
         */
        private boolean sessionActive() {
            return session.isActive();
        }

        /** 处理{@code Connecting}事件并更新官方连接的状态。 */
        @Override
        public void onConnecting() {
            botChannelRegistry.connecting(key());
        }

        /** 处理{@code Ready}事件并更新官方连接的状态。 */
        @Override
        public void onReady() {
            botChannelRegistry.connected(key());
        }

        /** 处理{@code Disconnected}事件并更新官方连接的状态。 */
        @Override
        public void onDisconnected() {
            botChannelRegistry.disconnected(key());
        }

        /**
         * 处理失败事件并更新官方连接的状态。
         *
         * @param failure 触发本次处理的异常或失败原因
         */
        @Override
        public void onFailure(Throwable failure) {
            botChannelRegistry.failed(key(), failure == null ? null : failure.getMessage());
        }

        /**
         * 提供对象在相应命名空间下的键。
         *
         * @return 对象在相应命名空间下的键
         */
        private BotChannelKey key() {
            return new BotChannelKey(platform(), record.botAccountId());
        }

        /** 入站执行器已经隔离协议回调，普通消息和辅助事件在此统一处理。 */
        @Override
        public void onDispatch(QqOfficialGatewayFrameDTO frame, long receivedAt, BooleanSupplier connectionValid)
            throws Exception {
            String eventType = frame.t();
            if (eventType == null)
                return;
            if (QqOfficialGatewayEventType.INTERACTION_CREATE.name().equals(eventType)) {
                dispatchInteraction(frame, receivedAt, connectionValid);
                return;
            }
            if (QqOfficialMessageContextFactory.chatType(eventType) == null) {
                return;
            }
            Object data = frame.data();
            QqOfficialGatewayEventDTO event = QqOfficialGatewayCodec.event(objectMapper, data);
            Optional<BotMessageContext> context = QqOfficialMessageContextFactory.from(record.botAccountId(), eventType,
                event, objectMapper.writeValueAsString(data));
            context.ifPresent(value -> {
                if (groupMessageEchoGuard.isOfficialEcho(value)) {
                    log.debug("忽略同群 OneBot 回声 trace={}", value.traceId());
                    return;
                }
                if (value.isGroupMessage() && value.message().stripLeading().startsWith("激活")) {
                    Matcher activation = GROUP_ACTIVATION.matcher(value.message().strip());
                    if (activation.matches()) {
                        String groupNumber = activation.group(1);
                        if (connectionValid.getAsBoolean()) {
                            activateGroup(value, groupNumber);
                        }
                        return;
                    }
                }
                commandIngressServiceProvider.getObject().accept(value.withReceivedAt(receivedAt), connectionValid);
            });
        }

        /**
         * 派发交互。
         *
         * @param frame 帧
         * @param receivedAt 接收时间时间
         * @param connectionValid 连接有效
         * @throws Exception 底层操作失败且无法在本层恢复
         */
        private void dispatchInteraction(QqOfficialGatewayFrameDTO frame, long receivedAt,
            BooleanSupplier connectionValid) throws Exception {
            if (!connectionValid.getAsBoolean())
                return;
            InteractionDTO event = objectMapper.convertValue(frame.data(), InteractionDTO.class);
            Optional<BotMessageContext> accepted = QqOfficialCommandInteraction.from(record.appId(),
                record.botAccountId(), frame.id(), event, objectMapper.writeValueAsString(frame.data()));
            if (accepted.isEmpty())
                return;
            BotMessageContext botMessageContext = accepted.get();
            // ACK 有三秒窗口；HTTP 和后续投递都运行在 SDK 入站执行器。
            apiClient.acknowledgeInteraction(botMessageContext.messageId());
            if (connectionValid.getAsBoolean())
                commandIngressServiceProvider.getObject().accept(botMessageContext.withReceivedAt(receivedAt),
                    connectionValid);
        }

        /**
         * 处理分派已拒绝事件并更新官方连接的状态。
         *
         * @param eventType 事件类型
         * @param failure 触发本次处理的异常或失败原因
         */
        @Override
        public void onDispatchRejected(String eventType, Throwable failure) {
            log.warn("QQ 官方机器人入站事件队列已满，实例={}，事件={}", record.instanceId(), eventType);
        }

        /**
         * 处理{@code activate}组相关状态。
         *
         * @param context 当前操作使用的机器人消息上下文
         * @param groupNumber 群号
         */
        private void activateGroup(BotMessageContext context, String groupNumber) {
            QqOfficialGroupActivation activation = qqOfficialGroupActivationProvider.getObject();
            String result = activation.activate(record.botAccountId(), groupNumber, context.conversationId());
            QqOfficialMessageSender qqOfficialMessageSender = qqOfficialMessageSenderProvider.getObject();
            List<BotMessageSendPermit> permits = qqOfficialMessageSender.reserve(context, 1);
            if (!permits.isEmpty()) {
                try (BotMessageSendPermit permit = permits.getFirst(); PreparedBotMessage reply =
                    qqOfficialMessageSender.prepare(context, List.of(new Text(result)), null, permit)) {
                    reply.send();
                }
            }
        }

    }

    /**
     * 校验QQ 官方网关客户端。
     *
     * @param record 记录
     */
    private void validate(BotChannelInstanceRecord record) {
        if (ObjUtil.isNull(record)) {
            throw new QqOfficialBusinessException(QqOfficialErrorCode.GATEWAY_INSTANCE_REQUIRED);
        }
        this.requireText(record.instanceId());
        this.requireText(record.botAccountId());
        this.requireText(record.appId());
        this.requireText(record.clientSecret());
        this.requireText(record.tokenUrl());
        this.requireText(record.apiBaseUrl());
        if (record.intents() < 0) {
            throw new QqOfficialBusinessException(QqOfficialErrorCode.GATEWAY_INTENTS_INVALID);
        }
        if (ObjUtil.isNull(record.gatewayConnectTimeout()) || record.gatewayConnectTimeout().isZero()
            || record.gatewayConnectTimeout().isNegative()) {
            throw new QqOfficialBusinessException(QqOfficialErrorCode.GATEWAY_TIMEOUT_INVALID);
        }
        if (ObjUtil.isNull(record.reconnectDelay()) || record.reconnectDelay().isNegative()) {
            throw new QqOfficialBusinessException(QqOfficialErrorCode.GATEWAY_RECONNECT_INVALID);
        }
    }

    /**
     * 校验必需的文本。
     *
     * @param value 接受本次校验或规范化的值
     */
    private void requireText(String value) {
        if (CharSequenceUtil.isBlank(value)) {
            throw new QqOfficialBusinessException(QqOfficialErrorCode.GATEWAY_FIELD_REQUIRED);
        }
    }
}
