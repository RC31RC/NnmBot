package com.nnm.bot.warframe.plugin.runtime.worldstate;

import com.nnm.bot.core.plugin.annotation.BotPluginCommand;
import com.nnm.bot.warframe.constant.WarframeCommandCodes;
import com.nnm.bot.warframe.runtime.mapper.worldstate.WarframeWorldStateProjector;

/** 当前 1999 日历的任务和奖励查询。 */
@BotPluginCommand(code = WarframeCommandCodes.CALENDAR_1999)
public final class Calendar1999Plugin extends AbstractWorldStateCommandPlugin {
    /**
     * 使用世界数据页面共用的当期日历投影。
     */
    public Calendar1999Plugin() {
        super(WarframeWorldStateProjector::calendar);
    }
}
