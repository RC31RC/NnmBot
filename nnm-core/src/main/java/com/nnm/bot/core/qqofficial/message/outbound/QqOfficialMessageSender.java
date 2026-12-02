package com.nnm.bot.core.qqofficial.message.outbound;

import com.nnm.bot.core.qqofficial.message.context.QqOfficialMessageSource;
import com.nnm.bot.core.messaging.constant.BotMessageConstants.PartKind;
import com.nnm.bot.core.messaging.model.BotMessageContext;
import com.nnm.bot.core.messaging.model.PreparedBotMessage;
import com.nnm.bot.core.messaging.model.BotMessageSendPermit;
import com.nnm.bot.core.channel.constant.BotChannelCapability;
import com.nnm.bot.core.channel.constant.BotPlatform;
import com.nnm.bot.core.messaging.sender.BotMessageSender;
import com.nnm.bot.core.qqofficial.gateway.QqOfficialGatewayClient;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Component;
import com.nnm.bot.core.messaging.model.BotMessagePart;
import java.util.List;

/** 将平台无关消息规划转换为 QQ 官方发送请求与临时素材。 */
@Component
public class QqOfficialMessageSender implements BotMessageSender {

    @Resource
    private QqOfficialGatewayClient gatewayClient;
    @Resource
    private QqOfficialPassiveReplyBudget replyBudget;

    @Override
    public BotPlatform platform() {
        return BotPlatform.QQ_OFFICIAL;
    }

    @Override
    public boolean canReserve(BotMessageContext context, int count) {
        return replyBudget.canReserve(context, count);
    }

    @Override
    public List<BotMessageSendPermit> reserve(BotMessageContext context, int count) {
        return replyBudget.reserve(context, count);
    }

    @Override
    public boolean supports(BotMessageContext context, BotChannelCapability capability) {
        return supportsCapability(capability, supportsMedia(context));
    }

    @Override
    public boolean supportsComposition(BotMessageContext context, List<PartKind> parts) {
        return supportsParts(parts, supportsMedia(context));
    }

    /** 群聊主动发送和被动回复共用 QQ 能力，由平台校验具体账号的资格。 */
    static boolean supportsCapability(BotChannelCapability capability, boolean media) {
        return switch (capability) {
            case TEXT_MESSAGE, MARKDOWN_MESSAGE, NATIVE_KEYBOARD -> true;
            case IMAGE_MESSAGE, FILE_MESSAGE -> media;
            default -> false;
        };
    }

    static boolean supportsParts(List<PartKind> parts, boolean media) {
        if (parts.contains(PartKind.IMAGE)) {
            // QQ 单次只携带一张图片，可同时附正文和键盘。
            return media && parts.stream().filter(kind -> kind == PartKind.IMAGE).count() == 1
                && parts.stream().noneMatch(kind -> kind == PartKind.FILE);
        }
        if (parts.contains(PartKind.FILE))
            return media
                && (parts.equals(List.of(PartKind.FILE)) || parts.equals(List.of(PartKind.TEXT, PartKind.FILE)));
        return !parts.isEmpty();
    }

    private boolean supportsMedia(BotMessageContext context) {
        return context.nativeSource(QqOfficialMessageSource.class).supportsMedia();
    }

    @Override
    public PreparedBotMessage prepare(BotMessageContext context, List<BotMessagePart> blocks, String mentionUserId,
        BotMessageSendPermit permit) {
        return this.gatewayClient.apiClient(context.botAccountId())
            .prepare(context.nativeSource(QqOfficialMessageSource.class), blocks, permit);
    }
}
