package com.nnm.bot.core.onebot.connection;

import com.mikuac.shiro.core.Bot;
import com.mikuac.shiro.core.CoreEvent;
import com.nnm.bot.core.channel.model.BotChannelKey;
import com.nnm.bot.core.channel.registry.BotChannelRegistry;
import com.nnm.bot.core.channel.constant.BotPlatform;
import jakarta.annotation.Resource;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Primary;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.WebSocketSession;

/** 将 Shiro OneBot 在线状态桥接到核心渠道连接注册表。 */
@Primary
@Component
public class OneBotConnectionEvent extends CoreEvent {

    private static final Logger log = LoggerFactory.getLogger(OneBotConnectionEvent.class);
    @Resource
    private BotChannelRegistry botChannelRegistry;

    /**
     * 构建 OneBot 连接进入在线状态的事件。
     *
     * @param bot 机器人
     */
    @Override
    public void online(Bot bot) {
        this.botChannelRegistry.connected(key(bot.getSelfId()));
        log.info("OneBot connected, botId={}", bot.getSelfId());
    }

    /**
     * 处理{@code offline}相关状态。
     *
     * @param account 账号
     */
    @Override
    public void offline(long account) {
        this.botChannelRegistry.disconnected(key(account));
        log.warn("OneBot disconnected, botId={}", account);
    }

    /**
     * 检查会话是否满足条件。
     *
     * @param webSocketSession WebSocket会话
     * @return 检查通过时返回 true
     */
    @Override
    public boolean session(WebSocketSession webSocketSession) {
        log.debug("OneBot WebSocket session established, remoteAddress={}", webSocketSession.getRemoteAddress());
        return true;
    }

    /**
     * 提供对象在相应命名空间下的键。
     *
     * @param account 账号
     * @return 对象在相应命名空间下的键
     */
    private static BotChannelKey key(long account) {
        return new BotChannelKey(BotPlatform.ONEBOT, String.valueOf(account));
    }
}
