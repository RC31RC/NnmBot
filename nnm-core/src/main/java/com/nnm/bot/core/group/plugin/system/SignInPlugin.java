package com.nnm.bot.core.group.plugin.system;

import com.nnm.bot.core.plugin.api.BotPlugin;
import com.nnm.bot.core.plugin.annotation.BotPluginCommand;
import com.nnm.bot.core.plugin.api.CommandInvocation;
import com.nnm.bot.core.plugin.api.CommandResult;
import com.nnm.bot.core.plugin.constant.SystemCommandCodes;
import com.nnm.bot.core.group.service.GroupCommandService;
import com.nnm.bot.core.group.pojo.dto.GroupCommandOutcomeDTO;
import com.nnm.bot.core.group.pojo.dto.PointBalanceDTO;
import com.nnm.bot.core.group.provider.SignInCardProvider;
import jakarta.annotation.Resource;

/**
 * 群组签到命令。签到对象是逻辑群组成员，不是后台系统用户。
 */
@BotPluginCommand(code = SystemCommandCodes.SIGN_IN)
public class SignInPlugin extends BotPlugin<Void> {

    /** 仅组装图文，签到积分和金币由命令守卫统一结算。 */
    @Resource
    private SignInCardProvider signInCardProvider;

    @Resource
    private GroupCommandService groupCommandService;

    /**
     * 执行签到插件命令，并组装可供回复层投递的数据。
     *
     * @param invocation 已经匹配的命令及其触发消息上下文
     * @param parsed 解析完成的
     * @return 包含业务状态和待回复内容的命令结果
     */
    @Override
    public CommandResult handle(CommandInvocation invocation, Void parsed) {
        GroupCommandOutcomeDTO outcome = groupCommandService.signIn(invocation.context());
        if (outcome.rejected())
            return CommandResult.rejected(outcome.text());
        PointBalanceDTO balance = outcome.balance();
        return CommandResult.htmlWithFallback(signInCardProvider.card(balance, invocation.context()), outcome.text());
    }

}
