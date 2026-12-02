package com.nnm.bot.core.group.plugin.system;

import cn.hutool.core.text.CharSequenceUtil;

import com.nnm.bot.core.plugin.api.BotPlugin;
import com.nnm.bot.core.group.constant.BotGroupErrorCode;
import com.nnm.bot.core.plugin.annotation.BotPluginCommand;
import com.nnm.bot.core.plugin.api.CommandInvocation;
import com.nnm.bot.core.plugin.api.CommandResult;
import com.nnm.bot.core.plugin.constant.MatchType;
import com.nnm.bot.core.plugin.constant.SystemCommandCodes;
import com.nnm.bot.core.group.service.GroupCommandService;
import com.nnm.bot.core.group.pojo.dto.GroupCommandOutcomeDTO;
import jakarta.annotation.Resource;

/**
 * 在 QQ 官方群聊中申请关联 QQ 号。
 */
@BotPluginCommand(code = SystemCommandCodes.BIND, matchType = MatchType.PREFIX)
public class BindQqPlugin extends BotPlugin<Void, String> {

    @Override
    protected String usageText(CommandInvocation invocation) {
        return "发送「%s QQ号」绑定当前账号。".formatted(invocation.matchedAlias());
    }

    /**
     * 取得已匹配的命令参数，供业务命令解析。
     *
     * @param invocation 当前命令调用
     * @param prepared 无额外准备输入
     * @return 已规范化的命令参数
     */
    @Override
    protected String parse(CommandInvocation invocation, Void prepared) {
        String arguments = invocation.arguments() == null ? "" : CharSequenceUtil.trim(invocation.arguments());
        return arguments.matches("[0-9]{5,20}") ? arguments : null;
    }

    @Resource
    private GroupCommandService groupCommandService;

    @Override
    public CommandResult handle(CommandInvocation invocation, Void prepared, String parsed) {
        if (parsed == null) {
            return CommandResult.rejected(BotGroupErrorCode.BINDING_QQ_INVALID.getMessage());
        }
        GroupCommandOutcomeDTO outcome = groupCommandService.bindQq(invocation.context(), parsed);
        return outcome.rejected() ? CommandResult.rejected(outcome.text()) : CommandResult.text(outcome.text());
    }

}
