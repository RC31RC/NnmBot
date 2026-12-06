package com.nnm.bot.core.plugin.api;

import com.nnm.bot.core.plugin.constant.CommandExecutionConstants.CommandErrorCode;
import com.nnm.bot.common.error.SystemException;
import com.nnm.bot.core.plugin.constant.CommandPresentationConstants.CompositionPolicy;

import java.util.List;

/** 通知等多逻辑消息使用的渠道内容；命令结果不经过此多消息模型。 */
public record ReplyMessage(List<ReplyBlock> blocks, List<ReplyAction> actions, CompositionPolicy composition) {
    /**
     * 初始化回复消息持有的状态与依赖。
     *
     * @param blocks 内容块
     * @param actions 交互集合
     * @param composition 组合
     */
    public ReplyMessage {
        blocks = List.copyOf(blocks);
        actions = List.copyOf(actions);
        if (blocks.isEmpty())
            throw new SystemException(CommandErrorCode.DELIVERY_PLAN_INVALID, "A logical message requires content");
    }

    /**
     * 用指定可消费的正文构造回复内容。
     *
     * @param blocks 内容块
     * @return 可消费的正文
     */
    public static ReplyMessage content(List<ReplyBlock> blocks) {
        return new ReplyMessage(blocks, List.of(), null);
    }
}
