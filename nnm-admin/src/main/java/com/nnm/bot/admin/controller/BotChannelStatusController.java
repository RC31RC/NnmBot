package com.nnm.bot.admin.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import com.nnm.bot.admin.service.bot.channel.impl.BotChannelStatusBroadcaster;
import com.nnm.bot.admin.pojo.vo.bot.channel.BotChannelStatusVO;
import com.nnm.bot.core.channel.registry.BotChannelRegistry.Subscription;
import jakarta.annotation.Resource;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

/** 管理端机器人实例运行状态的 SSE 订阅入口。 */
@Slf4j
@RestController
@RequestMapping("/api/admin/bot-instances")
public class BotChannelStatusController {

    /** 共享状态采集与连接发送。 */
    @Resource
    private BotChannelStatusBroadcaster botChannelStatusBroadcaster;

    /**
     * 打开机器人状态流。
     *
     * @return 在连接关闭、超时或发送失败时解除订阅的 SSE 响应
     */
    @GetMapping(value = "/events", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    @SaCheckPermission("bot:instance:view")
    public SseEmitter events() {
        SseEmitter emitter = new SseEmitter(0L);
        AtomicBoolean closed = new AtomicBoolean();
        AtomicReference<Subscription> subscription = new AtomicReference<>();

        Runnable cleanup = () -> {
            closed.set(true);
            Subscription value = subscription.getAndSet(null);
            if (value != null) {
                value.close();
            }
        };
        emitter.onCompletion(cleanup);
        emitter.onTimeout(cleanup);
        emitter.onError(ignored -> cleanup.run());

        try {
            Subscription registered = botChannelStatusBroadcaster.subscribe(snapshot -> {
                BotChannelStatusVO event = new BotChannelStatusVO(snapshot.instanceId(), snapshot.key().platform(),
                    snapshot.key().botAccountId(), snapshot.status(), snapshot.statusChangedAt(), snapshot.lastError());
                send(emitter, closed, "status", event);
            }, () -> send(emitter, closed, "keepalive", "ping"), failure -> {
                log.debug("机器人实例状态 SSE 发送失败", failure);
                cleanup.run();
                emitter.completeWithError(failure);
            });
            subscription.set(registered);
            // 容器可能在句柄赋值前关闭连接，补做一次无副作用的清理。
            if (closed.get()) {
                cleanup.run();
            }
        } catch (RuntimeException failure) {
            cleanup.run();
            emitter.completeWithError(failure);
        }
        return emitter;
    }

    /**
     * 发送机器人渠道状态。
     *
     * @param emitter {@code emitter}
     * @param closed {@code closed}
     * @param name 目标机器人渠道状态的名称
     * @param data 数据
     */
    private void send(SseEmitter emitter, AtomicBoolean closed, String name, Object data) {
        if (!closed.get()) {
            try {
                emitter.send(SseEmitter.event().name(name).data(data));
            } catch (IOException failure) {
                throw new UncheckedIOException(failure);
            }
        }
    }
}
