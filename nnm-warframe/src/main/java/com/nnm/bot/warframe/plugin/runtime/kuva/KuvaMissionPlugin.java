package com.nnm.bot.warframe.plugin.runtime.kuva;

import com.nnm.bot.core.plugin.annotation.BotPluginCommand;
import com.nnm.bot.core.plugin.api.BotPlugin;
import com.nnm.bot.core.plugin.api.CommandInvocation;
import com.nnm.bot.core.plugin.api.CommandResult;
import com.nnm.bot.core.plugin.constant.MatchType;
import com.nnm.bot.warframe.constant.WarframeCommandCodes;
import com.nnm.bot.warframe.runtime.pojo.query.kuva.WarframeKuvaMissionQuery;
import com.nnm.bot.warframe.runtime.service.kuva.WarframeKuvaMissionService;
import jakarta.annotation.Resource;

/** 查询当前缓存的赤毒任务，支持用任务或节点名称筛选。 */
@BotPluginCommand(code = WarframeCommandCodes.KUVA_MISSIONS, matchType = MatchType.PREFIX)
public final class KuvaMissionPlugin extends BotPlugin<Void, Void> {
    /** 管理端和命令共用的运行时排期查询。 */
    @Resource
    private WarframeKuvaMissionService missions;

    @Override
    public CommandResult handle(CommandInvocation invocation, Void prepared, Void parsed) {
        return CommandResult.html("赤毒任务",
            missions.page(new WarframeKuvaMissionQuery(invocation.arguments(), null, null)));
    }
}
