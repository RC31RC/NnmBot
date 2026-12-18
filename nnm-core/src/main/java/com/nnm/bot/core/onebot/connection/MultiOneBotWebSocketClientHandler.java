package com.nnm.bot.core.onebot.connection;

import cn.hutool.core.text.CharSequenceUtil;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.ObjUtil;

import com.mikuac.shiro.adapter.WebSocketClientHandler;
import com.mikuac.shiro.common.utils.PayloadSender;
import com.mikuac.shiro.common.utils.JsonObjectWrapper;
import com.mikuac.shiro.common.utils.JsonUtils;
import com.mikuac.shiro.constant.Connection;
import com.mikuac.shiro.core.Bot;
import com.mikuac.shiro.core.BotContainer;
import com.mikuac.shiro.core.BotFactory;
import com.mikuac.shiro.core.CoreEvent;
import com.mikuac.shiro.handler.ActionHandler;
import com.mikuac.shiro.handler.EventHandler;
import com.mikuac.shiro.properties.WebSocketProperties;
import com.mikuac.shiro.task.ShiroAsyncTask;
import com.nnm.bot.core.metrics.BotMetrics;
import io.micrometer.core.instrument.MeterRegistry;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.Resource;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ObjectNode;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.RejectedExecutionHandler;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Shiro 客户端处理器的多实例版本。
 *
 * <p>
 * Shiro 默认处理器在任一连接断开时会清空整个机器人容器， 多个 WebSocket 地址同时使用时会误伤其他账号，因此这里只清理当前会话。
 * </p>
 */
@Component
public class MultiOneBotWebSocketClientHandler extends WebSocketClientHandler {

    private final BotContainer botContainer;
    private final CoreEvent coreEvent;
    private final ThreadPoolTaskExecutor shiroTaskExecutor;
    private final ConcurrentMap<String, Set<Long>> sessionAccounts = new ConcurrentHashMap<>();
    @Resource
    private OneBotMessageArrivalCache oneBotMessageArrivalCache;
    /** 只统计 Shiro 执行器实际触发的调用方背压。 */
    @Resource
    private MeterRegistry meterRegistry;

    /** 保留 SDK 原有拒绝和关停语义，在初始化后包装默认策略。 */
    @PostConstruct
    void observeBackpressure() {
        ThreadPoolExecutor pool = shiroTaskExecutor.getThreadPoolExecutor();
        RejectedExecutionHandler previous = pool.getRejectedExecutionHandler();
        if (previous instanceof ThreadPoolExecutor.CallerRunsPolicy) {
            pool.setRejectedExecutionHandler((task, executor) -> {
                try {
                    if (!executor.isShutdown())
                        BotMetrics.event(meterRegistry, "onebot.callerRuns");
                } finally {
                    previous.rejectedExecution(task, executor);
                }
            });
        }
    }

    /** 校验同时取出对象树，避免对每个入站包重复解析。非法包仍交给 SDK 走原有处理路径。 */
    private static JsonObjectWrapper envelope(String payload) {
        try {
            JsonNode root = JsonUtils.getObjectMapper().readTree(payload);
            return root instanceof ObjectNode fields ? new JsonObjectWrapper(fields) : null;
        } catch (JacksonException invalid) {
            return null;
        }
    }

    /**
     * 初始化多项OneBot WebSocket客户端处理器持有的状态与依赖。
     *
     * @param eventHandler 事件处理器
     * @param botFactory 机器人工厂
     * @param actionHandler 交互处理器
     * @param shiroAsyncTask Shiro{@code Async}任务
     * @param botContainer 机器人{@code Container}
     * @param coreEvent {@code core}事件
     * @param webSocketProperties {@code ws}配置项
     * @param shiroTaskExecutor Shiro任务执行器
     */
    public MultiOneBotWebSocketClientHandler(EventHandler eventHandler, BotFactory botFactory,
        ActionHandler actionHandler, ShiroAsyncTask shiroAsyncTask, BotContainer botContainer, CoreEvent coreEvent,
        WebSocketProperties webSocketProperties,
        @Qualifier("shiroTaskExecutor") ThreadPoolTaskExecutor shiroTaskExecutor) {
        super(eventHandler, botFactory, actionHandler, shiroAsyncTask, botContainer, coreEvent, webSocketProperties,
            shiroTaskExecutor);
        this.botContainer = botContainer;
        this.coreEvent = coreEvent;
        this.shiroTaskExecutor = shiroTaskExecutor;
    }

    /**
     * 处理{@code track}账号相关状态。
     *
     * @param webSocketSession WebSocket会话
     * @param accountId 账号标识
     */
    public void trackAccount(WebSocketSession webSocketSession, long accountId) {
        sessionAccounts.computeIfAbsent(webSocketSession.getId(), ignored -> ConcurrentHashMap.newKeySet())
            .add(accountId);
    }

    /**
     * 处理文本消息。
     *
     * @param session 会话
     * @param message 消息
     */
    @Override
    protected void handleTextMessage(WebSocketSession session, TextMessage message) {
        long receivedAt = System.currentTimeMillis();
        JsonObjectWrapper jsonObjectWrapper = envelope(message.getPayload());
        Object selfId = jsonObjectWrapper == null ? null : jsonObjectWrapper.get(Connection.SELF_ID);
        String accountId = selfId == null ? null : selfId.toString();
        if (jsonObjectWrapper != null && accountId != null && "message".equals(jsonObjectWrapper.get("post_type"))
            && jsonObjectWrapper.get("message_id") != null) {
            oneBotMessageArrivalCache.record(session.getId(), accountId, jsonObjectWrapper.get("message_id").toString(),
                receivedAt);
        }
        if (ObjUtil.isNotNull(accountId)) {
            session.getAttributes().put(Connection.X_SELF_ID, accountId);
            long numericAccountId = parseAccountId(accountId);
            if (numericAccountId != 0L) {
                trackAccount(session, numericAccountId);
                if (!botContainer.robots.containsKey(numericAccountId)) {
                    afterConnectionEstablished(session);
                }
            }
        }
        super.handleTextMessage(session, message);
    }

    /**
     * 处理之后连接{@code Closed}相关状态。
     *
     * @param session 会话
     * @param status 状态
     */
    @Override
    public void afterConnectionClosed(WebSocketSession session, CloseStatus status) {
        PayloadSender.cleanupSessionLock(session.getId());
        Set<Long> accounts = sessionAccounts.remove(session.getId());
        if (CollUtil.isEmpty(accounts)) {
            long accountId = accountId(session);
            accounts = accountId == 0L ? Set.of() : Set.of(accountId);
        }
        for (long accountId : accounts) {
            removeSessionBot(session, accountId);
        }
    }

    // 移除当前会话的机器人
    /**
     * 移除会话机器人。
     *
     * @param session 会话
     * @param accountId 账号标识
     */
    private void removeSessionBot(WebSocketSession session, long accountId) {
        AtomicReference<Bot> removed = new AtomicReference<>();
        botContainer.robots.computeIfPresent(accountId, (key, bot) -> {
            if (ObjUtil.isNotNull(bot.getSession()) && session.getId().equals(bot.getSession().getId())) {
                removed.set(bot);
                return null;
            }
            return bot;
        });
        if (ObjUtil.isNull(removed.get())) {
            return;
        }
        CompletableFuture.runAsync(() -> coreEvent.offline(accountId), shiroTaskExecutor);
    }

    /**
     * 解析账号标识。
     *
     * @param accountId 账号标识
     * @return 解析账号标识
     */
    private static long parseAccountId(String accountId) {
        if (CharSequenceUtil.isBlank(accountId)) {
            return 0L;
        }
        String normalized = CharSequenceUtil.trim(accountId);
        if (!normalized.chars().allMatch(Character::isDigit)) {
            return 0L;
        }
        String significant = normalized.replaceFirst("^0+(?!$)", "");
        if (significant.length() > 19
            || (significant.length() == 19 && significant.compareTo("9223372036854775807") > 0)) {
            return 0L;
        }
        return Long.parseLong(normalized);
    }

    /**
     * 计算或读取账号标识。
     *
     * @param session 会话
     * @return 账号标识
     */
    private static long accountId(WebSocketSession session) {
        Object value = session.getAttributes().get("x-self-id");
        if (value instanceof Number number) {
            return number.longValue();
        }
        return ObjUtil.isNull(value) ? 0L : parseAccountId(value.toString());
    }
}
