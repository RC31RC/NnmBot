package com.nnm.bot.core.plugin.api;

import com.nnm.bot.core.messaging.model.RelatedCommand;
import java.util.List;

/**
 * 将消息输入转换为命令参数，调用业务服务并编排回复块。
 *
 * @param <A> 类型化命令参数；无参命令使用 Void
 */
public abstract class BotPlugin<A> {

    /**
     * 在前缀命令占用队列前，仅根据文本或内存状态校验参数是否属于本命令。
     *
     * @param arguments 已从触发词后提取的文本
     * @return 是否接管这条消息
     */
    public boolean acceptsArguments(String arguments) {
        return true;
    }

    /** 前置和后置复用同一入站校验。需要额外防误触的命令可收紧条件，禁止查库或远程调用。 */
    public boolean acceptsLeadingArguments(String arguments) {
        return acceptsArguments(arguments);
    }

    /** 开启前置匹配时追加的简短示例，使用当前生效的触发词。 */
    public String leadingArgumentsExample(CommandInvocation invocation) {
        return "";
    }

    /**
     * 可选的子命令入口，仅根据参数返回目标编码和剩余参数。匹配时只转交一次，由目标命令完成准入和解析。
     *
     * @return 无独立目标时返回 null
     */
    public CommandTargetDTO argumentTarget(String arguments) {
        return null;
    }

    /** 无参数时是否需要执行插件来组装个性化说明或交互菜单。 */
    public boolean handlesEmptyArguments() {
        return false;
    }

    /** @return 是否可以用直接发送或引用的图片作为命令输入 */
    public boolean acceptsImageInput() {
        return false;
    }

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
     * 提供正常结果图片底部的简短用法。可空参数的命令可单独提供图内说明。
     *
     * @param invocation 用于示例的命令与触发词
     * @return 适合显示在结果里的说明
     */
    public String resultUsage(CommandInvocation invocation) {
        ReplyBlock.HtmlData<?> instructions = usage(invocation);
        return instructions == null ? null : instructions.plainText();
    }

    /**
     * 关联命令的统一入口。只声明目标编码和参数，回复层再解析当前触发词和渠道呈现。
     *
     * @param columns 本组每行按钮数，范围 1 至 5
     * @param commands 按展示顺序排列的目标命令及参数
     * @return 由回复层按渠道编译的导航块
     */
    public static ReplyBlock.Navigation navigation(int columns, List<RelatedCommand> commands) {
        return new ReplyBlock.Navigation(columns, commands);
    }

    /**
     * 执行业务并组装回复；事务和异常回复由命令入口处理。
     *
     * @param invocation 当前命令调用
     * @param input 已解析或绑定的参数
     * @return 尚未渲染和发送的逻辑回复，静默结束时返回 null
     */
    public abstract CommandResult handle(CommandInvocation invocation, A input);
}
