package com.nnm.bot.core.group.plugin.system;

import cn.hutool.core.text.CharSequenceUtil;

import com.nnm.bot.core.plugin.api.BotPlugin;
import com.nnm.bot.core.group.constant.BotGroupErrorCode;
import com.nnm.bot.core.plugin.annotation.BotPluginCommand;
import com.nnm.bot.core.plugin.api.CommandInvocation;
import com.nnm.bot.core.plugin.api.CommandResult;
import com.nnm.bot.core.plugin.api.ReplyBlock;
import com.nnm.bot.core.plugin.constant.MatchType;
import com.nnm.bot.core.plugin.constant.SystemCommandCodes;
import com.nnm.bot.core.group.service.GroupCommandService;
import com.nnm.bot.core.group.pojo.dto.GroupCommandOutcomeDTO;
import jakarta.annotation.Resource;

/**
 * 在 QQ 官方群聊中申请关联 QQ 号。
 */
@BotPluginCommand(code = SystemCommandCodes.BIND, matchType = MatchType.PREFIX, readOnly = false)
public class BindQqPlugin extends BotPlugin<String> {

    /**
     * 提供命令的使用说明回复块。
     *
     * @param invocation 已经匹配的命令及其触发消息上下文
     * @return 命令的使用说明回复块
     */
    @Override
    public ReplyBlock.HtmlData<?> usage(CommandInvocation invocation) {
        return ReplyBlock.HtmlData.usage("发送「%s QQ号」绑定当前账号。".formatted(invocation.matchedAlias()));
    }

    /**
     * 取得已匹配的命令参数，供业务命令解析。
     *
     * @param invocation 当前命令调用
     * @return 已规范化的命令参数
     */
    @Override
    public String parse(CommandInvocation invocation) {
        String arguments = invocation.arguments() == null ? "" : CharSequenceUtil.trim(invocation.arguments());
        return arguments.matches("[0-9]{5,20}") ? arguments : null;
    }

    @Resource
    private GroupCommandService groupCommandService;

    /**
     * 执行{@code Bind}QQ插件命令，并组装可供回复层投递的数据。
     *
     * @param invocation 已经匹配的命令及其触发消息上下文
     * @param parsed 解析完成的
     * @return 包含业务状态和待回复内容的命令结果
     */
    @Override
    public CommandResult handle(CommandInvocation invocation, String parsed) {
        if (parsed == null) {
            return CommandResult.rejected(BotGroupErrorCode.BINDING_QQ_INVALID.getMessage());
        }
        GroupCommandOutcomeDTO outcome = groupCommandService.bindQq(invocation.context(), parsed);
        return outcome.rejected() ? CommandResult.rejected(outcome.text()) : CommandResult.text(outcome.text());
    }

}
