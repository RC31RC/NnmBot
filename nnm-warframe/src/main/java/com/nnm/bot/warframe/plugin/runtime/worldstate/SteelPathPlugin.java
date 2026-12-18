package com.nnm.bot.warframe.plugin.runtime.worldstate;

import com.nnm.bot.core.plugin.annotation.BotPluginCommand;
import com.nnm.bot.warframe.constant.WarframeCommandCodes;
import com.nnm.bot.warframe.runtime.service.vendor.WarframeVendorRotationService;

/** 将泰辛本周钢铁之路轮换及固定商品展示为命令回复。 */
@BotPluginCommand(code = WarframeCommandCodes.STEEL_PATH)
public class SteelPathPlugin extends AbstractWorldStateCommandPlugin {

    /**
     * 接入与世界状态页面共用的钢铁商人投影。
     *
     * @param warframeVendorRotationService 读取官方状态和已采纳清单的商人轮换服务
     */
    public SteelPathPlugin(WarframeVendorRotationService warframeVendorRotationService) {
        super(warframeVendorRotationService::steelPath);
    }
}
