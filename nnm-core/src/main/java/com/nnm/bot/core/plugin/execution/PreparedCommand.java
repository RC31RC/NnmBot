package com.nnm.bot.core.plugin.execution;

import com.nnm.bot.core.plugin.api.BotPlugin;
import com.nnm.bot.core.plugin.api.CommandResult;
import com.nnm.bot.core.plugin.constant.CommandExecutionConstants.CommandInputMode;

/**
 * 将调用与事务外得到的类型化参数绑定。
 *
 * @param call 已准入的命令
 * @param input 文本解析或协议绑定得到的参数
 * @param <A> 命令参数类型
 */
public record PreparedCommand<A>(CommandCall<A> call, A input) {
    /**
     * 文本调用统一在事务外解析，结构化调用直接使用绑定好的 DTO。
     *
     * @param call 已认领并通过准入的调用
     * @return 可交给业务事务或只读路径的命令
     */
    public static <A> PreparedCommand<A> prepare(CommandCall<A> call) {
        A parameters = call.input().mode() == CommandInputMode.TEXT ? call.plugin().parse(call.match().invocation())
            : call.input().parameters();
        return new PreparedCommand<>(call, parameters);
    }

    /**
     * 返回匹配结果。
     *
     * @return 命令匹配结果
     */
    public CommandMatch match() {
        return call.match();
    }

    /**
     * 返回插件。
     *
     * @return 机器人插件
     */
    public BotPlugin<A> plugin() {
        return call.plugin();
    }

    /**
     * 执行命令结果。
     *
     * @return 包含业务状态和待回复内容的命令结果
     */
    public CommandResult execute() {
        return plugin().handle(match().invocation(), input);
    }
}
