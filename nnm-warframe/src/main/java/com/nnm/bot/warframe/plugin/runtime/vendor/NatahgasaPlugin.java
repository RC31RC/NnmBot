package com.nnm.bot.warframe.plugin.runtime.vendor;

import com.nnm.bot.core.plugin.annotation.BotPluginCommand;
import com.nnm.bot.core.plugin.api.BotPlugin;
import com.nnm.bot.core.plugin.api.CommandInvocation;
import com.nnm.bot.core.plugin.api.CommandResult;
import com.nnm.bot.warframe.constant.WarframeCommandCodes;
import com.nnm.bot.warframe.runtime.service.vendor.WarframeVendorRotationService;
import jakarta.annotation.Resource;

/** 查询娜塔喀萨当周兑换清单。 */
@BotPluginCommand(code = WarframeCommandCodes.NATAHGASA)
public final class NatahgasaPlugin extends BotPlugin<Void> {
    /** 与大学习共用当周上报和官方名称索引。 */
    @Resource
    private WarframeVendorRotationService warframeVendorRotationService;

    /** 只读本地有效观测，未上报时不发起额外请求。 */
    @Override
    public CommandResult handle(CommandInvocation invocation, Void parsed) {
        return CommandResult.html(warframeVendorRotationService.natahgasa());
    }
}
