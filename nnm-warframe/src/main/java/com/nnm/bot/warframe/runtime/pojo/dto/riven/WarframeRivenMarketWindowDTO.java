package com.nnm.bot.warframe.runtime.pojo.dto.riven;

import java.util.List;

/** 已校验的单个段位窗口，一天内用于合并和计算热门榜。 */
public record WarframeRivenMarketWindowDTO(List<WarframeRivenMarketListingDTO> listings) {
}
