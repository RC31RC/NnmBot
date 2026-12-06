package com.nnm.bot.core.plugin.execution;

import com.nnm.bot.common.error.SystemException;
import com.nnm.bot.core.plugin.constant.CommandExecutionConstants.CommandErrorCode;
import com.nnm.bot.core.plugin.api.BotPlugin;
import com.nnm.bot.core.plugin.api.CommandInput;

/** 将命令、插件和输入类型绑定；所有协议调用均交给同一 Dispatcher。 */
public record CommandCall<A>(CommandMatch match, BotPlugin<A> plugin, CommandInput<A> input) {
    /**
     * 初始化命令{@code Call}持有的状态与依赖。
     *
     * @param match 匹配结果
     * @param plugin 插件
     * @param input 解析后的命令参数或预处理输入
     */
    public CommandCall {
        if (match == null || plugin == null || input == null || match.command().plugin() != plugin)
            throw new SystemException(CommandErrorCode.COMMAND_INPUT_INVALID, "命令输入必须属于当前命令的 Plugin");
    }

    /** 捕获异构注册表中的插件类型，创建机器人文本调用。 */
    public static CommandCall<?> text(CommandMatch match) {
        if (match == null)
            throw new SystemException(CommandErrorCode.COMMAND_INPUT_INVALID, "文本调用必须提供已匹配命令");
        return text(match, match.command().plugin());
    }

    /**
     * 用指定文字内容构造回复内容。
     *
     * @param match 匹配结果
     * @param plugin 插件
     * @return 文字内容
     */
    private static <A> CommandCall<A> text(CommandMatch match, BotPlugin<A> plugin) {
        return new CommandCall<>(match, plugin, CommandInput.text());
    }

    /** 创建已绑定 DTO 的调用，仍须经过 Dispatcher 的准入与事务管线。 */
    public static <A> CommandCall<A> structured(CommandMatch match, BotPlugin<A> plugin, A parameters) {
        return new CommandCall<>(match, plugin, CommandInput.structured(parameters));
    }

    /** 更新最新配置或会话身份时保留输入与插件的泛型关系。 */
    public CommandCall<A> withMatch(CommandMatch latest) {
        return new CommandCall<>(latest, plugin, input);
    }
}
