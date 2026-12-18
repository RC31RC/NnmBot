package com.nnm.bot.core.plugin.response;

import com.nnm.bot.core.messaging.model.BotMessageContext;
import com.nnm.bot.core.messaging.model.BotMessageReceipt;
import com.nnm.bot.core.messaging.model.BotMessageSendPermit;
import com.nnm.bot.core.messaging.model.BotProactiveTarget;
import com.nnm.bot.core.messaging.model.PreparedBotMessage;
import com.nnm.bot.core.messaging.sender.BotMessageSenderRouter;
import com.nnm.bot.core.messaging.sender.BotProactiveMessageSenderRouter;
import com.nnm.bot.core.plugin.constant.CommandDeliveryConstants.DeliveryStatus;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Component;

/** 将已编排的单条平台消息交给渠道准备和发送。 */
@Component
public class ReplyDeliveryExecutor {
    /** 按命令选定的会话准备被动回复或跨渠道回复。 */
    @Resource
    private BotMessageSenderRouter botMessageSenderRouter;
    /** 为独立主动通知准备渠道协议请求。 */
    @Resource
    private BotProactiveMessageSenderRouter botProactiveMessageSenderRouter;

    /**
     * 准备选路后的命令回复及渠道素材。
     *
     * @param botMessageContext 已选定的出站上下文
     * @param plan 已编排的平台消息
     * @param permit 对应消息的发送许可
     * @return 由调用方管理资源生命周期的待发送对象
     */
    public PreparedBotMessage prepare(BotMessageContext botMessageContext, ResponsePlan plan,
        BotMessageSendPermit permit) {
        return botMessageSenderRouter.prepare(botMessageContext, plan.parts(), plan.mentionUserId(), permit);
    }

    /**
     * 准备选定目标的主动通知。
     *
     * @param botProactiveTarget 主动通知的实际目标
     * @param plan 已编排的平台消息
     * @return 由调用方管理资源生命周期的待发送对象
     */
    public PreparedBotMessage prepare(BotProactiveTarget botProactiveTarget, ResponsePlan plan) {
        return botProactiveMessageSenderRouter.prepare(botProactiveTarget, plan.parts());
    }

    /**
     * 提交已经准备好的平台消息，返回接受回执对应的报告项。
     *
     * @param message 待发送的单条平台消息
     * @param plan 对应的消息计划，用于关联逻辑消息和分片
     * @param botAccountId 实际发送账号
     * @return 渠道接受后的投递结果
     * @throws RuntimeException 发送未得到接受回执时传播渠道异常
     */
    public DeliveryReport.Item send(PreparedBotMessage message, ResponsePlan plan, String botAccountId) {
        BotMessageReceipt receipt = message.send();
        return new DeliveryReport.Item(plan.logicalMessage(), plan.part(), botAccountId, receipt.platformMessageId(),
            DeliveryStatus.ACCEPTED, null);
    }
}
