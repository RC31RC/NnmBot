package com.nnm.bot.core.qqofficial.message.outbound;

import com.nnm.bot.core.qqofficial.message.context.QqOfficialMessageSource;
import com.nnm.bot.core.messaging.constant.BotMessageConstants.PartKind;
import com.nnm.bot.core.channel.constant.BotChannelCapability;
import com.nnm.bot.core.channel.constant.BotPlatform;
import com.nnm.bot.qqsdk.constant.QqOfficialChatType;
import com.nnm.bot.core.messaging.model.BotMessagePart;
import com.nnm.bot.core.messaging.model.BotMessageSendPermit;
import com.nnm.bot.core.messaging.model.BotProactiveTarget;
import com.nnm.bot.core.messaging.model.PreparedBotMessage;
import com.nnm.bot.core.messaging.sender.BotProactiveMessageSender;
import com.nnm.bot.core.qqofficial.gateway.QqOfficialGatewayClient;
import jakarta.annotation.Resource;
import java.util.List;
import org.springframework.stereotype.Component;

/** 向已选定的 QQ 官方群目标提交主动消息，由平台校验发送资格。 */
@Component
public class QqOfficialProactiveMessageSender implements BotProactiveMessageSender {
    @Resource
    private QqOfficialGatewayClient gatewayClient;

    @Override
    public BotPlatform platform() {
        return BotPlatform.QQ_OFFICIAL;
    }

    @Override
    public boolean supports(BotProactiveTarget target, BotChannelCapability capability) {
        return QqOfficialMessageSender.supportsCapability(capability, true);
    }

    @Override
    public boolean supportsComposition(BotProactiveTarget target, List<PartKind> parts) {
        return QqOfficialMessageSender.supportsParts(parts, true);
    }

    @Override
    public PreparedBotMessage prepare(BotProactiveTarget target, List<BotMessagePart> parts) {
        QqOfficialMessageSource source = new QqOfficialMessageSource("PROACTIVE_GROUP_MESSAGE",
            QqOfficialChatType.GROUP, target.conversationId(), null, target.botAccountId(), null, null);
        return gatewayClient.apiClient(target.botAccountId()).prepare(source, parts,
            BotMessageSendPermit.unrestricted());
    }
}
