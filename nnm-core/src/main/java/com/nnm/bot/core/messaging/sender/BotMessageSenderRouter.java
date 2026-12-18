package com.nnm.bot.core.messaging.sender;

import com.nnm.bot.core.messaging.constant.BotMessageConstants.PartKind;
import cn.hutool.core.util.ObjUtil;

import com.nnm.bot.common.error.BusinessException;
import com.nnm.bot.core.channel.constant.BotChannelCapability;
import com.nnm.bot.core.channel.constant.BotChannelErrorCode;
import com.nnm.bot.core.channel.constant.BotPlatform;
import com.nnm.bot.core.messaging.model.BotMessageContext;
import com.nnm.bot.core.messaging.model.PreparedBotMessage;
import com.nnm.bot.core.messaging.model.BotMessageSendPermit;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Component;
import org.springframework.util.Assert;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import com.nnm.bot.core.messaging.model.BotMessagePart;

/**
 * 根据消息上下文中的平台选择协议发送器。
 *
 * <p>
 * 它只负责平台协议路由；展示选择和降级由 ReplyPlanner 在发送前完成。
 * </p>
 */
@Component
public class BotMessageSenderRouter {

    @Resource
    private List<BotMessageSender> botMessageSenders;

    private Map<BotPlatform, BotMessageSender> senders = Map.of();

    /** 初始化机器人消息发送器路由器的运行状态与依赖资源。 */
    @PostConstruct
    private void initialize() {
        // 数据库实例可在运行期新增，路由只绑定协议，账号由适配器在发送时解析。
        Map<BotPlatform, BotMessageSender> registry = new HashMap<>();
        for (BotMessageSender botMessageSender : this.botMessageSenders) {
            BotMessageSender previous = registry.put(botMessageSender.platform(), botMessageSender);
            if (ObjUtil.isNotNull(previous)) {
                throw new BusinessException(BotChannelErrorCode.SENDER_REGISTRATION_CONFLICT);
            }
        }
        this.senders = Map.copyOf(registry);
    }

    /**
     * 判断当前实现是否支持指定能力。
     *
     * @param botMessageContext 机器人消息上下文
     * @param capability 能力
     * @return 当前实现是否支持指定能力
     */
    public boolean supports(BotMessageContext botMessageContext, BotChannelCapability capability) {
        return this.sender(botMessageContext).supports(botMessageContext, capability);
    }

    /**
     * 判断当前实现是否支持组合。
     *
     * @param context 当前操作使用的机器人消息上下文
     * @param parts 分片集合
     * @return 当前实现是否支持组合
     */
    public boolean supportsComposition(BotMessageContext context, List<PartKind> parts) {
        return this.sender(context).supportsComposition(context, parts);
    }

    /**
     * 判断当前条件是否允许预留。
     *
     * @param context 当前操作使用的机器人消息上下文
     * @param count 数量
     * @return 当前条件是否允许预留
     */
    public boolean canReserve(BotMessageContext context, int count) {
        return this.sender(context).canReserve(context, count);
    }

    /**
     * 返回符合当前条件的预留集合。
     *
     * @param context 当前操作使用的机器人消息上下文
     * @param count 数量
     * @return 匹配到的机器人消息发送许可列表
     */
    public List<BotMessageSendPermit> reserve(BotMessageContext context, int count) {
        return this.sender(context).reserve(context, count);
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
    public PreparedBotMessage prepare(BotMessageContext context, List<BotMessagePart> blocks, String mentionUserId,
        BotMessageSendPermit permit) {
        return this.sender(context).prepare(context, blocks, mentionUserId, permit);
    }

    /**
     * 返回发送器。
     *
     * @param context 当前操作使用的机器人消息上下文
     * @return 机器人消息发送器
     */
    private BotMessageSender sender(BotMessageContext context) {
        Assert.notNull(context, "context must not be null");
        BotMessageSender sender = senders.get(context.platform());
        if (ObjUtil.isNull(sender)) {
            throw new BusinessException(BotChannelErrorCode.MESSAGE_SENDER_NOT_REGISTERED);
        }
        return sender;
    }
}
