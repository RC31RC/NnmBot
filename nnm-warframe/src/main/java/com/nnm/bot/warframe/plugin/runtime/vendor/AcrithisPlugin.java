package com.nnm.bot.warframe.plugin.runtime.vendor;

import com.nnm.bot.core.plugin.annotation.BotPluginCommand;
import com.nnm.bot.core.plugin.api.BotPlugin;
import com.nnm.bot.core.plugin.api.CommandInvocation;
import com.nnm.bot.core.plugin.api.CommandResult;
import com.nnm.bot.warframe.constant.WarframeCommandCodes;
import com.nnm.bot.warframe.runtime.service.worldstate.WarframeWeeklyRewardsService;
import jakarta.annotation.Resource;

/** 查询双衍王境言录使的本周轮换，与大学习共用同一份采纳结果。 */
@BotPluginCommand(code = WarframeCommandCodes.ACRITHIS)
public final class AcrithisPlugin extends BotPlugin<Void> {
    /** 读取官方目录、轮次及该轮人工确认或社区上报。 */
    @Resource
    private WarframeWeeklyRewardsService warframeWeeklyRewardsService;

    /** 缺报时仍展示本周截止时刻，不将可选目录当作已上架商品。 */
    @Override
    public CommandResult handle(CommandInvocation invocation, Void parsed) {
        return CommandResult.html(warframeWeeklyRewardsService.acrithisCard());
    }
}
