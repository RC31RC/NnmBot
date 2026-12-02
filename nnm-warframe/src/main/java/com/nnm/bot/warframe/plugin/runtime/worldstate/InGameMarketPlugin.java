package com.nnm.bot.warframe.plugin.runtime.worldstate;

import com.nnm.bot.core.plugin.annotation.BotPluginCommand;
import com.nnm.bot.warframe.constant.WarframeCommandCodes;
import com.nnm.bot.warframe.runtime.mapper.worldstate.WarframeWorldStateProjector;

/** 查看官方快照中的社区和传家宝商城分类。 */
@BotPluginCommand(code = WarframeCommandCodes.IN_GAME_MARKET)
public final class InGameMarketPlugin extends AbstractWorldStateCommandPlugin {
    /** 使用世界数据页面共用的展示投影。 */
    public InGameMarketPlugin() {
        super(WarframeWorldStateProjector::market);
    }
}
