package com.nnm.bot.core.plugin.api;

import java.util.List;

/**
 * 将消息输入转换为命令参数，调用业务服务并编排回复块。
 *
 * @param <A> 类型化命令参数；无参命令使用 Void
 */
public abstract class BotPlugin<A> {

    /**
     * 在命令事务外解析文本及所需附件。
     *
     * @param invocation 已准入的命令及消息上下文
     * @return 传给业务处理的参数，无参命令返回 null
     */
    public A parse(CommandInvocation invocation) {
        return null;
    }

    /**
     * 返回缺少输入时的用法块；可空参数的前缀命令允许直接执行。
     *
     * @param invocation 当前命中别名及消息上下文
     * @return 说明块，无需展示用法时返回 null
     */
    public ReplyBlock.HtmlData<?> usage(CommandInvocation invocation) {
        return null;
    }

    /**
     * 将同一回复的分页或其他关联操作组合成一个导航块。
     *
     * @param commands 按展示顺序排列的目标命令及参数
     * @return 由回复层按渠道编译的导航块
     */
    protected final ReplyBlock.Navigation navigation(List<RelatedCommand> commands) {
        return new ReplyBlock.Navigation(commands);
    }

    /**
     * 执行业务并组装回复；事务和异常回复由命令入口处理。
     *
     * @param invocation 当前命令调用
     * @param input 已解析或绑定的参数
     * @return 尚未渲染和发送的逻辑回复
     */
    public abstract CommandResult handle(CommandInvocation invocation, A input);
}
