package com.nnm.bot.warframe.runtime.pojo.dto.riven;

import java.util.List;

/** 同武器各平台的高价窗口与用于配对的低价窗口。 */
public record WarframeRivenMarketWindowsDTO(List<WarframeRivenMarketSampleDTO> high,
    List<WarframeRivenMarketSampleDTO> low) {
}
