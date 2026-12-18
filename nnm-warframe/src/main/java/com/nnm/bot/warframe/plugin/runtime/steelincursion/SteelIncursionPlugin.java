package com.nnm.bot.warframe.plugin.runtime.steelincursion;

import com.nnm.bot.core.plugin.annotation.BotPluginCommand;
import com.nnm.bot.core.plugin.api.BotPlugin;
import com.nnm.bot.core.plugin.api.CommandInvocation;
import com.nnm.bot.core.plugin.api.CommandResult;
import com.nnm.bot.core.plugin.constant.MatchType;
import com.nnm.bot.warframe.constant.WarframeCommandCodes;
import com.nnm.bot.warframe.runtime.pojo.query.steelincursion.WarframeSteelIncursionQuery;
import com.nnm.bot.warframe.runtime.pojo.vo.steelincursion.WarframeSteelIncursionManagementVO;
import com.nnm.bot.warframe.runtime.service.steelincursion.WarframeSteelIncursionService;
import jakarta.annotation.Resource;

/** 查询当前缓存的钢铁侵袭，支持用任务或节点名称筛选。 */
@BotPluginCommand(code = WarframeCommandCodes.STEEL_INCURSIONS, matchType = MatchType.PREFIX)
public final class SteelIncursionPlugin extends BotPlugin<Void> {
    /** 管理端和命令共用的运行时排期查询。 */
    @Resource
    private WarframeSteelIncursionService warframeSteelIncursionService;

    /** {@inheritDoc} */
    @Override
    public String resultUsage(CommandInvocation invocation) {
        return "「%1$s 歼灭」「%1$s 防御」".formatted(invocation.matchedAlias());
    }

    /**
     * 执行钢铁侵袭插件命令，并组装可供回复层投递的数据。
     *
     * @param invocation 已经匹配的命令及其触发消息上下文
     * @param parsed 解析完成的
     * @return 包含业务状态和待回复内容的命令结果
     */
    @Override
    public CommandResult handle(CommandInvocation invocation, Void parsed) {
        WarframeSteelIncursionManagementVO schedule = warframeSteelIncursionService
            .page(new WarframeSteelIncursionQuery(null, null, invocation.arguments(), null, null));
        return !invocation.arguments().isBlank() && schedule.available() && schedule.entries().records().isEmpty()
            ? null : CommandResult.html(schedule);
    }
}
