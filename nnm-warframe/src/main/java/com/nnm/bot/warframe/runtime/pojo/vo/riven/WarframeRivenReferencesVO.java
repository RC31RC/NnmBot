package com.nnm.bot.warframe.runtime.pojo.vo.riven;

import com.nnm.bot.warframe.runtime.pojo.vo.riven.WarframeRivenInsightsVO.DpsVO;
import com.nnm.bot.warframe.runtime.pojo.vo.riven.WarframeRivenInsightsVO.GuidanceVO;

/** 两路独立资料在当前回复等待窗口内可用的结果。 */
public record WarframeRivenReferencesVO(GuidanceVO guidance, DpsVO dps) {
}
