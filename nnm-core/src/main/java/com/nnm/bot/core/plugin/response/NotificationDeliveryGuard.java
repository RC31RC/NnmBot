package com.nnm.bot.core.plugin.response;

import com.nnm.bot.core.messaging.model.BotProactiveTarget;
import java.util.UUID;

/** owner 节点在每次平台提交前重新校验任务授权与当前群组绑定。 */
public interface NotificationDeliveryGuard {
    /**
     * 校验通知投递保护器。
     *
     * @param submissionId 提交标识
     * @param target 当前操作使用的机器人主动目标
     */
    void validate(UUID submissionId, BotProactiveTarget target);
}
