package com.nnm.bot.warframe.plugin.runtime.worldstate;

import com.nnm.bot.core.plugin.annotation.BotPluginCommand;
import com.nnm.bot.core.plugin.api.BotPlugin;
import com.nnm.bot.core.plugin.api.CommandInvocation;
import com.nnm.bot.core.plugin.api.CommandResult;
import com.nnm.bot.warframe.constant.WarframeCommandCodes;
import com.nnm.bot.warframe.runtime.service.worldstate.WarframeWeeklyRewardsService;
import jakarta.annotation.Resource;

/** 汇总本周奖励和四日轮换。 */
@BotPluginCommand(code = WarframeCommandCodes.WEEKLY_REWARDS)
public final class WeeklyRewardsPlugin extends BotPlugin<Void> {
    /** 按当前轮次收集奖励。 */
    @Resource
    private WarframeWeeklyRewardsService warframeWeeklyRewardsService;

    /** 仅提供奖励卡片，不包含任务目标。 */
    @Override
    public CommandResult handle(CommandInvocation invocation, Void parsed) {
        // 同一份快照包含全部来源和同日选项，交由模板按完整分组排列。
        return CommandResult.html(warframeWeeklyRewardsService.current());
    }
}
