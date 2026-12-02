package com.nnm.bot.core.plugin.execution;

import com.nnm.bot.core.plugin.api.BotPlugin;
import com.nnm.bot.core.plugin.api.CommandResult;
import java.util.Optional;
import java.util.function.Supplier;

/**
 * 将命令调用与自己的准备结果绑定，避免异构注册表丢失泛型关系。
 *
 * @param call 已完成准入的命令及参数来源
 * @param input 事务外准备结果
 * @param taskExecuted 本次调用是否执行过准备任务
 * @param <P> 准备结果的类型
 * @param <A> 类型化参数的类型
 */
public record PreparedCommand<P, A>(CommandCall<P, A> call, P input, boolean taskExecuted) {
    /**
     * 在业务事务外执行当前调用的准备步骤。
     *
     * @param call 已认领并通过准入的调用
     * @param beforeTask 只有本次实际存在准备任务时执行的前置检查
     * @return 绑定准备结果的执行任务
     */
    public static <P, A> PreparedCommand<P, A> prepare(CommandCall<P, A> call, Runnable beforeTask) {
        Optional<Supplier<P>> task = call.plugin().preparation(call.match().invocation(), call.input());
        if (task.isEmpty())
            return new PreparedCommand<>(call, null, false);
        beforeTask.run();
        return new PreparedCommand<>(call, task.get().get(), true);
    }

    public CommandMatch match() {
        return call.match();
    }

    public BotPlugin<P, A> plugin() {
        return call.plugin();
    }

    /** 两种输入在同一个 Spring 事务代理内执行。 */
    public CommandResult execute() {
        return call.plugin().invoke(call.match().invocation(), input, call.input());
    }
}
