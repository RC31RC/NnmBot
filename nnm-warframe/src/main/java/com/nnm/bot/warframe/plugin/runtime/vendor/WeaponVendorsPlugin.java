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
public final class WeaponVendorsPlugin extends BotPlugin<Void> {
    /** 提供管理端与命令共用的轮换数据和商品图片。 */
    @Resource
    private WarframeVendorRotationService warframeVendorRotationService;

    /**
     * 执行武器{@code Vendors}插件命令，并组装可供回复层投递的数据。
     *
     * @param invocation 已经匹配的命令及其触发消息上下文
     * @param parsed 解析完成的
     * @return 包含业务状态和待回复内容的命令结果
     */
    @Override
    public CommandResult handle(CommandInvocation invocation, Void parsed) {
        return CommandResult.html(warframeVendorRotationService.weapons());
    }
}
