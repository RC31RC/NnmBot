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
    private QqOfficialGatewayClient qqOfficialGatewayClient;
    @Resource
    private QqOfficialPassiveReplyBudget qqOfficialPassiveReplyBudget;

    /**
     * 提供该实现适用的机器人渠道平台。
     *
     * @return 该实现适用的机器人渠道平台
     */
    @Override
    public BotPlatform platform() {
        return BotPlatform.QQ_OFFICIAL;
    }

    /**
     * 判断当前条件是否允许预留。
     *
     * @param botMessageContext 机器人消息上下文
     * @param count 数量
     * @return 当前条件是否允许预留
     */
    @Override
    public boolean canReserve(BotMessageContext botMessageContext, int count) {
        return qqOfficialPassiveReplyBudget.canReserve(botMessageContext, count);
    }

    /**
     * 返回符合当前条件的预留集合。
     *
     * @param context 当前操作使用的机器人消息上下文
     * @param count 数量
     * @return 匹配到的机器人消息发送许可列表
     */
    @Override
    public List<BotMessageSendPermit> reserve(BotMessageContext context, int count) {
        return qqOfficialPassiveReplyBudget.reserve(context, count);
    }

    /**
     * 判断当前实现是否支持指定能力。
     *
     * @param context 当前操作使用的机器人消息上下文
     * @param capability 能力
     * @return 当前实现是否支持指定能力
     */
    @Override
    public boolean supports(BotMessageContext context, BotChannelCapability capability) {
        return supportsCapability(capability, supportsMedia(context));
    }

    /**
     * 判断当前实现是否支持组合。
     *
     * @param context 当前操作使用的机器人消息上下文
     * @param parts 分片集合
     * @return 当前实现是否支持组合
     */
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

    /**
     * 判断当前实现是否支持分片集合。
     *
     * @param parts 分片集合
     * @param media 媒体
     * @return 当前实现是否支持分片集合
     */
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

    /**
     * 判断当前实现是否支持媒体。
     *
     * @param context 当前操作使用的机器人消息上下文
     * @return 当前实现是否支持媒体
     */
    private boolean supportsMedia(BotMessageContext context) {
        return context.nativeSource(QqOfficialMessageSource.class).supportsMedia();
    }

    /**
     * 准备预处理完成的机器人消息。
     *
     * @param context 当前操作使用的机器人消息上下文
     * @param blocks 内容块
     * @param mentionUserId 提及后台用户标识
     * @param permit 许可
     * @return 预处理完成的机器人消息
     */
    @Override
    public PreparedBotMessage prepare(BotMessageContext context, List<BotMessagePart> blocks, String mentionUserId,
        BotMessageSendPermit permit) {
        if (context.isGroupMessage() && blocks.stream()
            .anyMatch(block -> block instanceof BotMessagePart.Text text && !text.mentions().isEmpty()))
            blocks = blocks.stream().map(QqOfficialMemberMarkdown::render).toList();
        return this.qqOfficialGatewayClient.apiClient(context.botAccountId())
            .prepare(context.nativeSource(QqOfficialMessageSource.class), blocks, permit);
    }
}
