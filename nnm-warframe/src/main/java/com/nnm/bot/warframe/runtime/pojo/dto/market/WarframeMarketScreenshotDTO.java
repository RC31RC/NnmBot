package com.nnm.bot.warframe.runtime.pojo.dto.market;

import java.util.List;

/** 截图按格保留物品名，奖励选择界面的候选项不可相加。 */
public record WarframeMarketScreenshotDTO(List<String> names, boolean rewardSelection) {
    /** 固化本次识别的物品顺序。 */
    public WarframeMarketScreenshotDTO {
        names = List.copyOf(names);
    }
}
