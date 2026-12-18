package com.nnm.bot.warframe.runtime.pojo.query.riven;

import com.nnm.bot.warframe.runtime.constant.WarframeRivenAnalysisConstants.SpliceLayout;

/** 按武器名选择融合配方，按目标卡型计算满级参考范围。 */
public record WarframeRivenSpliceQuery(String weaponName, SpliceLayout layout) {
}
