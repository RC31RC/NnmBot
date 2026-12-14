package com.nnm.bot.warframe.plugin.runtime.worldstate;

import com.nnm.bot.core.plugin.annotation.BotPluginCommand;
import com.nnm.bot.warframe.constant.WarframeCommandCodes;
import com.nnm.bot.warframe.runtime.constant.WarframeBountyCycleConstants.Syndicate;
import com.nnm.bot.warframe.runtime.mapper.worldstate.WarframeWorldStateProjector;

/** 查询熔城联盟的官方赏金轮换和已采纳的候选奖励池。 */
@BotPluginCommand(code = WarframeCommandCodes.TAU_BOUNTIES)
public final class TauBountiesPlugin extends AbstractWorldStateCommandPlugin {
    /** 与管理端共用熔城赏金的本轮投影。 */
    public TauBountiesPlugin() {
        super(state -> WarframeWorldStateProjector.bountyCycle(state, Syndicate.FORNAX));
    }
}
