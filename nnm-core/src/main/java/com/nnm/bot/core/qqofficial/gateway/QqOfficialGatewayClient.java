package com.nnm.bot.core.qqofficial.gateway;

import com.nnm.bot.qqsdk.config.QqOfficialConnection;
import com.nnm.bot.qqsdk.config.QqOfficialGatewayOptions;
import com.nnm.bot.core.messaging.model.BotMessageContext;
import java.util.Optional;
import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.text.CharSequenceUtil;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.nnm.bot.common.http.NnmRestClientFactory;
import com.nnm.bot.common.config.http.HttpClientProperties;
import com.nnm.bot.core.channel.model.BotChannelKey;
import com.nnm.bot.core.channel.port.BotChannelConnector;
import com.nnm.bot.core.channel.runtime.ClusterBotRuntime;
import com.nnm.bot.core.channel.registry.BotChannelRegistry;
import com.nnm.bot.core.channel.model.BotChannelInstanceRecord;
import com.nnm.bot.qqsdk.constant.QqOfficialErrorCode;
import com.nnm.bot.core.channel.constant.BotPlatform;
import com.nnm.bot.core.plugin.execution.CommandIngressService;
import com.nnm.bot.core.qqofficial.api.QqOfficialApiClient;
import com.nnm.bot.core.qqofficial.api.QqOfficialBusinessException;
import com.nnm.bot.core.qqofficial.api.QqOfficialMediaCache;
import com.nnm.bot.core.qqofficial.config.QqMediaUploadProperties;
import com.nnm.bot.qqsdk.config.QqOfficialGatewayProperties;
import com.nnm.bot.qqsdk.gateway.dto.QqOfficialGatewayEventDTO;
import com.nnm.bot.qqsdk.api.QqOfficialTokenClient;
import com.nnm.bot.qqsdk.api.QqOfficialHttpExchange;
import com.nnm.bot.qqsdk.api.QqOfficialSpringTransport;
import com.nnm.bot.qqsdk.api.QqOfficialTransport;
import com.nnm.bot.qqsdk.config.QqOfficialRequestPolicy;
import com.nnm.bot.qqsdk.gateway.QqOfficialGatewayCodec;
import com.nnm.bot.qqsdk.gateway.QqOfficialGatewayListener;
import com.nnm.bot.qqsdk.gateway.QqOfficialGatewaySession;
import com.nnm.bot.qqsdk.gateway.QqOfficialGatewayTimers;
import com.nnm.bot.qqsdk.gateway.QqOfficialGatewayExecutor;
import com.nnm.bot.core.qqofficial.message.inbound.QqOfficialGroupActivation;
import com.nnm.bot.core.qqofficial.message.outbound.QqOfficialMessageSender;
import com.nnm.bot.core.messaging.model.BotMessagePart.Text;
import com.nnm.bot.core.messaging.model.BotMessageSendPermit;

import com.nnm.bot.core.qqofficial.message.inbound.QqOfficialMessageContextFactory;
import com.nnm.bot.core.qqofficial.message.context.QqOfficialCommandInteraction;
import com.nnm.bot.qqsdk.constant.QqOfficialGatewayEventType;
import com.nnm.bot.qqsdk.gateway.dto.QqOfficialEventPayloadDTO.InteractionDTO;
import jakarta.annotation.Resource;
import jakarta.annotation.PreDestroy;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.SmartLifecycle;
import org.springframework.core.task.AsyncTaskExecutor;
import org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler;
import org.springframework.http.client.ClientHttpRequestFactory;
import org.springframework.stereotype.Component;

import java.util.List;
import java.net.URI;
import java.util.regex.Pattern;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executor;
import java.util.function.BooleanSupplier;
import java.util.concurrent.locks.ReentrantLock;
import com.nnm.bot.core.messaging.model.PreparedBotMessage;
import java.util.regex.Matcher;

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
    private static final Pattern GROUP_ACTIVATION = Pattern.compile("激活\\s+([1-9][0-9]{0,18})");

    private final ReentrantLock lifecycleLock = new ReentrantLock();

    @Override
    public BotPlatform platform() {
        return BotPlatform.QQ_OFFICIAL;
    }

    /** 为 SDK 的签名素材 PUT 提供应用级 TLS、代理和传输超时。 */
    @Resource
    private ClientHttpRequestFactory requestFactory;
    /** 为每个机器人创建保留 HTTP 状态的官方 JSON API 代理。 */
    @Resource
    private NnmRestClientFactory restClientFactory;
    /** 提供官方 API 共用的响应上限、读取超时与 GET 重试策略。 */
    @Resource
    private HttpClientProperties httpClientProperties;
    /** 按机器人和目标会话复用仍有效的 QQ 素材引用。 */
    @Resource
    private QqOfficialMediaCache mediaCache;
    /** 约束共享分片池及每次上传批次的并行度。 */
    @Resource
    private QqMediaUploadProperties mediaUploadProperties;
    /** 配置 Gateway 完整载荷上限和入站执行器预算。 */
    @Resource
    private QqOfficialGatewayProperties gatewayProperties;
    /** 多账号共享的分片上传和确认工作池。 */
    @Resource(name = "qqMediaPartExecutor")
    private Executor mediaPartExecutor;
    /** 解码 Gateway 事件和官方接口响应。 */
    @Resource
    private ObjectMapper objectMapper;
    /** 延迟取得通用命令入口，避免与回复渠道建立启动循环。 */
    @Resource
    private ObjectProvider<CommandIngressService> commandIngressProvider;
    /** 承接 SDK 的业务事件回调，与 WebSocket 协议线程隔离。 */
    @Resource(name = "qqOfficialInboundExecutor")
    private QqOfficialGatewayExecutor inboundExecutor;
    /** 单独承担获取令牌和建立连接等可能阻塞的操作。 */
    @Resource(name = "webSocketConnectExecutor")
    private AsyncTaskExecutor connectionExecutor;
    /** 触发 QQ 会话的心跳、握手超时与重连。 */
    @Resource(name = "scheduledExecutor")
    private ThreadPoolTaskScheduler scheduler;
    /** 将 SDK 会话结果同步为应用渠道状态。 */
    @Resource
    private BotChannelRegistry channelRegistry;
    /** 为单个 QQ 账号取得当前进程的连接租约检查。 */
    @Resource
    private ObjectProvider<ClusterBotRuntime> clusterProvider;
    /** 接收渠道适配层截获的群激活请求。 */
    @Resource
    private ObjectProvider<QqOfficialGroupActivation> groupActivationProvider;
    /** 在原 QQ 会话回送群激活结果。 */
    @Resource
    private ObjectProvider<QqOfficialMessageSender> messageSenderProvider;
    private final ConcurrentHashMap<String, OfficialConnection> connections = new ConcurrentHashMap<>();
    private volatile boolean running;

    public QqOfficialApiClient apiClient(String botAccountId) {
        return this.connections.values().stream()
            .filter(connection -> connection.record.botAccountId().equals(botAccountId)).findFirst()
            .map(connection -> connection.apiClient)
            .orElseThrow(() -> new QqOfficialBusinessException(QqOfficialErrorCode.GATEWAY_CHANNEL_NOT_REGISTERED));
    }

    @Override
    public void start() {
        if (this.running) {
            return;
        }
        this.running = true;
        this.connections.values().forEach(connection -> connection.session.start());
    }

    @Override
    public void stop() {
        stop(() -> {
        });
    }

    @Override
    public void stop(Runnable callback) {
        this.running = false;
        this.connections.values().forEach(connection -> connection.session.stop());
        callback.run();
    }

    @PreDestroy
    void destroy() {
        stop();
        connections.values().forEach(connection -> connection.session.close());
        connections.clear();
    }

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

    @Override
    public boolean isRunning() {
        return this.running;
    }

    @Override
    public boolean isAutoStartup() {
        return false;
    }

    @Override
    public int getPhase() {
        return Integer.MAX_VALUE;
    }

    private final class OfficialConnection implements QqOfficialGatewayListener {
        private final BotChannelInstanceRecord record;
        private final QqOfficialApiClient apiClient;
        private final QqOfficialGatewaySession session;

        private OfficialConnection(BotChannelInstanceRecord record) {
            this.record = record;
            BotChannelKey key = new BotChannelKey(platform(), record.botAccountId());
            BooleanSupplier lease = clusterProvider.getObject().guard(key);
            QqOfficialConnection connection = new QqOfficialConnection(record.appId(), record.clientSecret(),
                record.tokenUrl(), record.apiBaseUrl(), record.gatewayUrl());
            QqOfficialHttpExchange exchange = restClientFactory.createClient(URI.create(record.apiBaseUrl()),
                QqOfficialHttpExchange.class, httpClientProperties.getMaxResponseBodyBytes());
            QqOfficialRequestPolicy requestPolicy = new QqOfficialRequestPolicy(httpClientProperties.getReadTimeout(),
                Math.toIntExact(Math.min(Integer.MAX_VALUE - 1L, httpClientProperties.getMaxResponseBodyBytes())),
                httpClientProperties.getMaxAttempts(), httpClientProperties.getRetryBackoff(),
                httpClientProperties.getRetryMaxBackoff());
            QqOfficialTransport transport =
                new QqOfficialSpringTransport(exchange, requestFactory, objectMapper, requestPolicy);
            QqOfficialTokenClient tokens = new QqOfficialTokenClient(transport, connection);
            // API 请求与 Gateway 共享实例租约，SDK 负责单条连接的协议状态。
            this.apiClient =
                new QqOfficialApiClient(transport, tokens, connection, () -> sessionActive() && lease.getAsBoolean(),
                    mediaCache, mediaPartExecutor, mediaUploadProperties.partWorkers());
            QqOfficialGatewayOptions options = new QqOfficialGatewayOptions(record.gatewayConnectTimeout(),
                record.reconnectDelay(), record.intents() | QqOfficialGatewayEventType.INTERACTION_CREATE.intent(), 0,
                1, gatewayProperties.maxPayloadChars());
            this.session = new QqOfficialGatewaySession(tokens, apiClient::gatewayUrl, objectMapper,
                new QqOfficialGatewayTimers(scheduler::schedule, scheduler::scheduleAtFixedRate), connectionExecutor,
                inboundExecutor, options, lease, this);
        }

        private boolean sessionActive() {
            return session.isActive();
        }

        @Override
        public void onConnecting() {
            channelRegistry.connecting(key());
        }

        @Override
        public void onReady() {
            channelRegistry.connected(key());
        }

        @Override
        public void onDisconnected() {
            channelRegistry.disconnected(key());
        }

        @Override
        public void onFailure(Throwable failure) {
            channelRegistry.failed(key(), failure);
        }

        private BotChannelKey key() {
            return new BotChannelKey(platform(), record.botAccountId());
        }

        /** 入站执行器已经隔离协议回调，普通消息和辅助事件在此统一处理。 */
        @Override
        public void onDispatch(String eventType, Object data, long receivedAt, BooleanSupplier connectionValid)
            throws Exception {
            if (QqOfficialGatewayEventType.INTERACTION_CREATE.name().equals(eventType)) {
                dispatchInteraction(data, receivedAt, connectionValid);
                return;
            }
            if (QqOfficialMessageContextFactory.chatType(eventType) == null) {
                return;
            }
            QqOfficialGatewayEventDTO event = QqOfficialGatewayCodec.event(objectMapper, data);
            Optional<BotMessageContext> context = QqOfficialMessageContextFactory.from(record.botAccountId(), eventType,
                event, objectMapper.writeValueAsString(data));
            context.ifPresent(value -> {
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
                commandIngressProvider.getObject().accept(value.withReceivedAt(receivedAt), connectionValid);
            });
        }

        private void dispatchInteraction(Object data, long receivedAt, BooleanSupplier connectionValid)
            throws Exception {
            if (!connectionValid.getAsBoolean())
                return;
            InteractionDTO event = objectMapper.convertValue(data, InteractionDTO.class);
            Optional<BotMessageContext> accepted = QqOfficialCommandInteraction.from(record.appId(),
                record.botAccountId(), event, objectMapper.writeValueAsString(data));
            if (accepted.isEmpty())
                return;
            BotMessageContext context = accepted.get();
            // ACK 有三秒窗口；HTTP 和后续投递都运行在 SDK 入站执行器。
            apiClient.acknowledgeInteraction(context.messageId());
            if (connectionValid.getAsBoolean())
                commandIngressProvider.getObject().accept(context.withReceivedAt(receivedAt), connectionValid);
        }

        @Override
        public void onDispatchRejected(String eventType, Throwable failure) {
            log.warn("QQ 官方机器人入站事件队列已满，实例={}，事件={}", record.instanceId(), eventType);
        }

        private void activateGroup(BotMessageContext context, String groupNumber) {
            QqOfficialGroupActivation activation = groupActivationProvider.getObject();
            String result = activation.activate(record.botAccountId(), groupNumber, context.conversationId());
            QqOfficialMessageSender sender = messageSenderProvider.getObject();
            List<BotMessageSendPermit> permits = sender.reserve(context, 1);
            if (!permits.isEmpty()) {
                try (BotMessageSendPermit permit = permits.getFirst();
                    PreparedBotMessage reply = sender.prepare(context, List.of(new Text(result)), null, permit)) {
                    reply.send();
                }
            }
        }

    }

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

    private void requireText(String value) {
        if (CharSequenceUtil.isBlank(value)) {
            throw new QqOfficialBusinessException(QqOfficialErrorCode.GATEWAY_FIELD_REQUIRED);
        }
    }
}
