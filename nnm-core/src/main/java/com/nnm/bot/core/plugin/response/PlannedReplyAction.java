package com.nnm.bot.core.plugin.response;

import com.nnm.bot.common.error.SystemException;
import com.nnm.bot.core.messaging.model.BotMessagePart;
import com.nnm.bot.core.plugin.api.ReplyAction;
import com.nnm.bot.core.plugin.constant.CommandDeliveryConstants.Presentation;
import com.nnm.bot.core.plugin.constant.CommandExecutionConstants.CommandErrorCode;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/** 动作保留独立身份；文字降级不丢失动作归属和实际展示方式。 */
public record PlannedReplyAction(ReplyAction action, Presentation presentation, int row) {
    /**
     * 初始化{@code Planned}回复交互持有的状态与依赖。
     *
     * @param action 需要编排的回复交互
     * @param presentation 呈现
     * @param row 原生键盘行号，从零开始，文字和省略操作不占行
     */
    public PlannedReplyAction {
        Objects.requireNonNull(action, "action");
        Objects.requireNonNull(presentation, "presentation");
        if (action.required() && !presentation.usesText() && presentation != Presentation.NATIVE) {
            throw new SystemException(CommandErrorCode.DELIVERY_PLAN_INVALID, "Required action cannot be omitted");
        }
    }

    /** 命令回复和主动卡片统一在此生成原生键盘，文字与省略的操作不占行。 */
    public static Optional<BotMessagePart.Keyboard> keyboard(List<PlannedReplyAction> actions) {
        List<BotMessagePart.Button> buttons =
            actions.stream().filter(action -> action.presentation() == Presentation.NATIVE)
                .map(action -> new BotMessagePart.Button(action.action().label(), action.action().value(),
                    action.action() instanceof ReplyAction.Link, action.row()))
                .toList();
        return buttons.isEmpty() ? Optional.empty() : Optional.of(new BotMessagePart.Keyboard(buttons));
    }
}
