package com.nnm.bot.core.onebot.message.inbound;

import com.nnm.bot.core.group.cache.GroupMessageEchoGuard;
import com.nnm.bot.core.onebot.connection.OneBotMessageArrivalCache;
import com.nnm.bot.core.messaging.model.BotMessageContext;
import org.springframework.web.socket.WebSocketSession;
import com.mikuac.shiro.annotation.AnyMessageHandler;
import com.mikuac.shiro.annotation.common.Shiro;
import com.mikuac.shiro.core.Bot;
import com.mikuac.shiro.dto.event.message.AnyMessageEvent;
import com.nnm.bot.core.plugin.execution.CommandIngressService;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

/**
 * OneBot 入站消息适配器。
 *
 * <p>
 * 返回值仅表示命令链是否接管消息。已匹配但满载/停机拒绝仍返回 true， 不让后续 SDK 处理器重复执行；异常不伪装成未匹配。
 * </p>
 */
@Slf4j
@Shiro
@Component
public class OneBotInboundMessageHandler {
    /** 在渠道边界拦截同群机器人回送，避免再次进入命令链。 */
    @Resource
    private GroupMessageEchoGuard groupMessageEchoGuard;

    @Resource
    private CommandIngressService commandIngressService;
    @Resource
    private OneBotMessageArrivalCache oneBotMessageArrivalCache;

    // @GuildMessageHandler
    // @PrivateMessageHandler
    // @GroupMessageHandler
    /**
     * 处理消息事件并更新OneBot{@code Inbound}消息处理器的状态。
     *
     * @param bot 机器人
     * @param event 事件
     * @return 检查通过时返回 true
     */
    @AnyMessageHandler
    public boolean onMessage(Bot bot, AnyMessageEvent event) {
        WebSocketSession webSocketSession = bot.getSession();
        long receivedAt = oneBotMessageArrivalCache.receivedAt(webSocketSession.getId(),
            String.valueOf(bot.getSelfId()), String.valueOf(event.getMessageId()));
        BotMessageContext botMessageContext = OneBotMessageContextFactory.from(bot, event).withReceivedAt(receivedAt);
        if (groupMessageEchoGuard.isOneBotSender(botMessageContext))
            return true;
        return commandIngressService.accept(botMessageContext, webSocketSession::isOpen).handled();
    }
}
