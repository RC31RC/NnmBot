package com.nnm.bot.core.plugin.response;

import com.nnm.bot.core.messaging.model.RelatedCommand;
import com.nnm.bot.core.plugin.api.CommandInvocation;
import com.nnm.bot.core.plugin.api.ReplyAction;
import java.util.List;

/** 将业务声明转换为可由渠道编排的命令，不执行目标命令，也不代替实际点击者鉴权。 */
public interface CommandRelatedActionProvider {
    /**
     * @param invocation 源命令及实际命中词，主动提醒无入站命令时为空
     * @param commands 按展示顺序排列的目标及参数
     * @return 当前仍可构造的操作
     */
    List<ReplyAction> actions(CommandInvocation invocation, List<RelatedCommand> commands);
}
