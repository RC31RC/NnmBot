package com.nnm.bot.warframe.plugin.runtime.worldstate;

import com.nnm.bot.core.plugin.annotation.BotPluginCommand;
import com.nnm.bot.warframe.constant.WarframeCommandCodes;
import com.nnm.bot.warframe.runtime.mapper.worldstate.WarframeWorldStateProjector;

/** 查看当前社区活动进度和寻呼机消息。 */
@BotPluginCommand(code = WarframeCommandCodes.TEMPORARY_ACTIVITIES)
public final class TemporaryActivitiesPlugin extends AbstractWorldStateCommandPlugin {
    /** 使用世界数据页面共用的展示投影。 */
    public TemporaryActivitiesPlugin() {
        super(WarframeWorldStateProjector::temporaryActivities);
    }
}
