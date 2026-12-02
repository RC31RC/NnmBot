package com.nnm.bot.warframe.plugin.runtime.steelincursion;

import com.nnm.bot.core.plugin.annotation.BotPluginCommand;
import com.nnm.bot.core.plugin.api.BotPlugin;
import com.nnm.bot.core.plugin.api.CommandInvocation;
import com.nnm.bot.core.plugin.api.CommandResult;
import com.nnm.bot.core.plugin.constant.MatchType;
import com.nnm.bot.warframe.constant.WarframeCommandCodes;
import com.nnm.bot.warframe.runtime.pojo.query.steelincursion.WarframeSteelIncursionQuery;
import com.nnm.bot.warframe.runtime.service.steelincursion.WarframeSteelIncursionService;
import jakarta.annotation.Resource;

/** 查询当前缓存的钢铁侵袭，支持用任务或节点名称筛选。 */
@BotPluginCommand(code = WarframeCommandCodes.STEEL_INCURSIONS, matchType = MatchType.PREFIX)
public final class SteelIncursionPlugin extends BotPlugin<Void, Void> {
    /** 管理端和命令共用的运行时排期查询。 */
    @Resource
    private WarframeSteelIncursionService missions;

    @Override
    public CommandResult handle(CommandInvocation invocation, Void prepared, Void parsed) {
        return CommandResult.html("钢铁侵袭",
            missions.page(new WarframeSteelIncursionQuery(null, null, invocation.arguments(), null, null)));
    }
}
