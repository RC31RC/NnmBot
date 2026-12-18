package com.nnm.bot.core.plugin.api;

import com.nnm.bot.core.plugin.constant.CommandExecutionConstants.CommandErrorCode;
import com.nnm.bot.common.error.SystemException;
import com.nnm.bot.core.plugin.constant.CommandPresentationConstants.CompositionPolicy;

import java.util.List;

/** 一条逻辑消息的正文、交互操作和投递组合约束。 */
public record ReplyMessage(List<ReplyBlock> blocks, List<ReplyBlock.Actions> actionGroups,
    CompositionPolicy composition) {
    /**
     * 初始化回复消息持有的状态与依赖。
     *
     * @param blocks 内容块
     * @param actionGroups 按命令指定的列数分组的操作
     * @param composition 组合
     */
    public ReplyMessage {
        blocks = List.copyOf(blocks);
        actionGroups = List.copyOf(actionGroups);
        if (blocks.isEmpty())
            throw new SystemException(CommandErrorCode.DELIVERY_PLAN_INVALID, "A logical message requires content");
    }

    /** 计算全部按钮组的操作数。 */
    public int actionCount() {
        return actionGroups.stream().mapToInt(group -> group.items().size()).sum();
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
