package com.nnm.bot.core.plugin.response.receipt;

import com.nnm.bot.core.channel.constant.BotPlatform;
import com.nnm.bot.core.messaging.exception.BotChannelCapabilityException;
import com.nnm.bot.core.messaging.exception.BotMessageNotSentException;
import com.nnm.bot.core.messaging.exception.BotMessageRejectedException;
import com.nnm.bot.core.plugin.constant.CommandDeliveryConstants.DeliveryStatus;
import com.nnm.bot.core.plugin.response.DeliveryReport;
import com.nnm.bot.core.plugin.response.ResponsePlan;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;

/** 统一处理命令回复和主动通知的投递回执，渠道处理器接收各自的协议异常。 */
@Service
public class DeliveryReceiptService {

    /** 每个实际发送渠道只注册一个未知回执处理器。 */
    private final Map<BotPlatform, UnknownDeliveryHandler> handlers;

    /** @param handlers 已注册的渠道回执处理器 */
    public DeliveryReceiptService(List<UnknownDeliveryHandler> handlers) {
        this.handlers = handlers.stream()
            .collect(Collectors.toUnmodifiableMap(UnknownDeliveryHandler::platform, Function.identity()));
    }

    /**
     * 根据提交边界和异常语义判断一次失败的状态。
     *
     * @param attempted 是否进入该条消息的发送动作
     * @param failure 终止此次投递的异常
     * @return 本条消息的失败状态
     */
    public DeliveryStatus failureStatus(boolean attempted, RuntimeException failure) {
        if (!attempted || failure instanceof BotMessageNotSentException)
            return DeliveryStatus.NOT_SENT;
        if (failure instanceof BotMessageRejectedException || failure instanceof BotChannelCapabilityException)
            return DeliveryStatus.REJECTED;
        return DeliveryStatus.UNKNOWN;
    }

    /**
     * 清理资源后生成最终报告，并将 UNKNOWN 项目交给实际发送渠道。
     *
     * @param deliveryReceiptContext 出站关联信息
     * @param items 各条消息的发送结果
     * @param plans 已形成的渠道消息计划
     * @param cleanupFailures 资源清理诊断
     * @param failure 原发送异常，正常完成时为空
     * @return 最终投递报告
     */
    public DeliveryReport finish(DeliveryReceiptContextDTO deliveryReceiptContext, List<DeliveryReport.Item> items,
        List<ResponsePlan> plans, List<String> cleanupFailures, RuntimeException failure) {
        DeliveryReport report = DeliveryReport.from(items, plans, cleanupFailures);
        if (failure == null)
            return report;
        for (DeliveryReport.Item item : report.items()) {
            if (item.status() == DeliveryStatus.UNKNOWN) {
                handleUnknown(new UnknownDeliveryDTO(deliveryReceiptContext.platform(), item.instance(),
                    deliveryReceiptContext.conversationId(), deliveryReceiptContext.correlationId(),
                    deliveryReceiptContext.commandCode(), item.logicalMessage(), item.part(), failure));
            }
        }
        return report;
    }

    /**
     * 处理未知。
     *
     * @param delivery 投递
     */
    private void handleUnknown(UnknownDeliveryDTO delivery) {
        UnknownDeliveryHandler unknownDeliveryHandler = handlers.get(delivery.platform());
        if (unknownDeliveryHandler == null)
            return;
        try {
            unknownDeliveryHandler.handle(delivery);
        } catch (RuntimeException failure) {
            // 后续处理只补充诊断，发送状态和原异常仍由最终报告表达。
            if (failure != delivery.cause())
                delivery.cause().addSuppressed(failure);
        }
    }
}
