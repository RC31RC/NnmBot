package com.nnm.bot.warframe.plugin.runtime.worldstate;

import com.nnm.bot.core.plugin.annotation.BotPluginCommand;
import com.nnm.bot.warframe.constant.WarframeCommandCodes;
import com.nnm.bot.warframe.runtime.constant.WarframeBountyCycleConstants.Syndicate;
import com.nnm.bot.warframe.runtime.mapper.worldstate.WarframeWorldStateProjector;

/** 查询科维兽本轮赏金和候选奖池。 */
@BotPluginCommand(code = WarframeCommandCodes.CAVIA)
public final class CaviaPlugin extends AbstractWorldStateCommandPlugin {
    /** 使用与世界数据页面一致的本轮任务和奖池。 */
    public CaviaPlugin() {
        super(state -> WarframeWorldStateProjector.bountyCycle(state, Syndicate.ENTRATI_LAB));
    }
}
