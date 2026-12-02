package com.nnm.bot.warframe.plugin.runtime.worldstate;

import com.nnm.bot.core.plugin.annotation.BotPluginCommand;
import com.nnm.bot.warframe.constant.WarframeCommandCodes;
import com.nnm.bot.warframe.runtime.constant.WarframeOpenWorldSyndicate;
import com.nnm.bot.warframe.runtime.mapper.worldstate.WarframeWorldStateProjector;

/** 查询英择谛当前赏金、声望和奖励资料。 */
@BotPluginCommand(code = WarframeCommandCodes.ENTRATI)
public final class EntratiPlugin extends AbstractWorldStateCommandPlugin {
    /** 使用世界数据页面共用的平原赏金投影。 */
    public EntratiPlugin() {
        super(
            state -> WarframeWorldStateProjector.syndicate(state, "英择谛", WarframeOpenWorldSyndicate.ENTRATI::matches));
    }
}
