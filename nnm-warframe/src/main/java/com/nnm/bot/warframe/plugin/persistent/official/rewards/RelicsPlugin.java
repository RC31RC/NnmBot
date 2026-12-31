package com.nnm.bot.warframe.plugin.persistent.official.rewards;

import com.nnm.bot.core.plugin.annotation.BotPluginCommand;
import com.nnm.bot.core.plugin.api.CommandInvocation;
import com.nnm.bot.core.plugin.api.CommandResult;
import com.nnm.bot.core.plugin.constant.MatchType;
import com.nnm.bot.warframe.constant.WarframeCommandCodes;
import com.nnm.bot.warframe.persistent.official.pojo.dto.rewards.WarframeRelicCommandDTO;

/** 查询遗物及其奖励。 */
@BotPluginCommand(code = WarframeCommandCodes.RELICS, matchType = MatchType.PREFIX)
public final class RelicsPlugin extends AbstractRelicPlugin {

    /**
     * 根据命令参数调用业务服务并组装命令结果。
     *
     * @param invocation 命令执行上下文，包含用户、作用域和已匹配参数。
     * @param parsed 已解析的遗物查询。
     * @return 有数据时的展示结果或输入错误，空结果返回 null。
     */
    @Override
    public CommandResult handle(CommandInvocation invocation, WarframeRelicCommandDTO parsed) {
        return relics(invocation, parsed);
    }
}
