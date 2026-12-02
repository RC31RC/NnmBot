package com.nnm.bot.warframe.plugin.runtime.worldstate;

import com.nnm.bot.core.plugin.annotation.BotPluginCommand;
import com.nnm.bot.warframe.constant.WarframeCommandCodes;
import com.nnm.bot.warframe.runtime.constant.WarframeOpenWorldSyndicate;
import com.nnm.bot.warframe.runtime.mapper.worldstate.WarframeWorldStateProjector;

/** 查询索拉里斯当前赏金、声望和奖励资料。 */
@BotPluginCommand(code = WarframeCommandCodes.SOLARIS)
public final class SolarisPlugin extends AbstractWorldStateCommandPlugin {
    /** 使用世界数据页面共用的平原赏金投影。 */
    public SolarisPlugin() {
        super(
            state -> WarframeWorldStateProjector.syndicate(state, "索拉里斯", WarframeOpenWorldSyndicate.SOLARIS::matches));
    }
}
