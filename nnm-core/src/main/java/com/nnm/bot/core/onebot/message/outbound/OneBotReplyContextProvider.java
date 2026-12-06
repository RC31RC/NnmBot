package com.nnm.bot.core.onebot.message.outbound;

import com.nnm.bot.core.onebot.message.context.OneBotMessageSource;
import com.mikuac.shiro.core.Bot;
import com.mikuac.shiro.core.BotContainer;
import com.mikuac.shiro.dto.event.message.AnyMessageEvent;
import com.nnm.bot.core.channel.model.BotChannelInstanceMetadata;
import com.nnm.bot.core.channel.port.BotReplyContextProvider;
import com.nnm.bot.core.messaging.constant.BotMessageScope;
import com.nnm.bot.core.channel.constant.BotPlatform;
import com.nnm.bot.core.group.domain.BotGroupBot;
import com.nnm.bot.core.messaging.model.BotMessageContext;
import cn.hutool.core.text.CharSequenceUtil;
import jakarta.annotation.Resource;
import java.util.Optional;
import org.springframework.stereotype.Component;

/** 为已配置且在线的 OneBot 群机器人创建主动回复上下文。 */
@Component
public class OneBotReplyContextProvider implements BotReplyContextProvider {
    @Resource
    private BotContainer botContainer;

    /**
     * 提供该实现适用的机器人渠道平台。
     *
     * @return 该实现适用的机器人渠道平台
     */
    @Override
    public BotPlatform platform() {
        return BotPlatform.ONEBOT;
    }

    /**
     * 创建OneBot回复上下文提供器。
     *
     * @param instance 实例
     * @param binding 绑定
     * @param origin 源站
     * @param senderId 发送者标识
     * @return 匹配到的结果，找不到时为空
     */
    @Override
    public Optional<BotMessageContext> create(BotChannelInstanceMetadata instance, BotGroupBot binding,
        BotMessageContext origin, String senderId) {
        Bot bot = botContainer.robots.get(Long.parseLong(instance.botAccountId()));
        if (bot == null)
            return Optional.empty();
        AnyMessageEvent event = new AnyMessageEvent();
        event.setMessageType("group");
        event.setSelfId(Long.parseLong(instance.botAccountId()));
        event.setGroupId(Long.parseLong(binding.getScopeKey()));
        // 不伪造用于提及的用户身份；适配器可在没有用户身份时发送。
        String effectiveSenderId = CharSequenceUtil.blankToDefault(senderId, "unknown");
        return Optional.of(BotMessageContext
            .of(BotPlatform.ONEBOT, BotMessageScope.GROUP, instance.botAccountId(), effectiveSenderId,
                binding.getScopeKey(), null, origin.rawMessage(), origin.message(), new OneBotMessageSource(bot, event))
            .withDispatchId(origin.dispatchId()));
    }
}
