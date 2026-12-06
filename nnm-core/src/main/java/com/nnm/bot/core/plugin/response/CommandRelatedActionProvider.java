package com.nnm.bot.core.plugin.response;

import com.nnm.bot.core.messaging.model.BotMessageContext;
import com.nnm.bot.core.plugin.api.RelatedCommand;
import com.nnm.bot.core.plugin.api.ReplyAction;
import com.nnm.bot.core.plugin.registry.RuntimeCommand;
import java.util.List;

/**
 * 将导航块的目标解析成当前渠道可规划的命令动作。实现只能返回受控的普通命令/链接动作，不能执行目标命令。
 */
public interface CommandRelatedActionProvider {
    /**
     * 提供当前场景可用的交互操作。
     *
     * @param context 当前操作使用的机器人消息上下文
     * @param current 当前
     * @param commands 命令
     * @return 当前场景可用的交互操作
     */
    List<ReplyAction> actions(BotMessageContext context, RuntimeCommand current, List<RelatedCommand> commands);
}
