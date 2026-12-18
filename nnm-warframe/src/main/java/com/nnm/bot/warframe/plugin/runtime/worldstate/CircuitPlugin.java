package com.nnm.bot.warframe.plugin.runtime.worldstate;

import com.nnm.bot.core.plugin.annotation.BotPluginCommand;
import com.nnm.bot.warframe.constant.WarframeCommandCodes;
import com.nnm.bot.warframe.persistent.curated.service.worldstate.WarframeCircuitRotationService;
import com.nnm.bot.warframe.runtime.mapper.worldstate.WarframeWorldStateProjector;

/** 一次查询普通回廊战甲和钢铁回廊灵化武器。 */
@BotPluginCommand(code = WarframeCommandCodes.CIRCUIT)
public class CircuitPlugin extends AbstractWorldStateCommandPlugin {
    /** 两条路线共用当前快照，分别核对下一周的轮换。 */
    public CircuitPlugin(WarframeCircuitRotationService warframeCircuitRotationService) {
        super(state -> WarframeWorldStateProjector.circuit(state, warframeCircuitRotationService::nextItems));
    }
}
