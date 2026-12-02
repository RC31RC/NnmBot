package com.nnm.bot.warframe.plugin.runtime.vendor;

import com.nnm.bot.core.plugin.annotation.BotPluginCommand;
import com.nnm.bot.core.plugin.api.BotPlugin;
import com.nnm.bot.core.plugin.api.CommandInvocation;
import com.nnm.bot.core.plugin.api.CommandResult;
import com.nnm.bot.warframe.constant.WarframeCommandCodes;
import com.nnm.bot.warframe.runtime.service.vendor.WarframeVendorRotationService;
import jakarta.annotation.Resource;

/** 查询两位玄骸商人的当期武器、兑换价格和已核对的元素加成。 */
@BotPluginCommand(code = WarframeCommandCodes.WEAPON_VENDORS)
public final class WeaponVendorsPlugin extends BotPlugin<Void, Void> {
    /** 提供管理端与命令共用的轮换数据和商品图片。 */
    @Resource
    private WarframeVendorRotationService rotations;

    @Override
    public CommandResult handle(CommandInvocation invocation, Void prepared, Void parsed) {
        return CommandResult.html("玄骸武器", rotations.weapons());
    }
}
