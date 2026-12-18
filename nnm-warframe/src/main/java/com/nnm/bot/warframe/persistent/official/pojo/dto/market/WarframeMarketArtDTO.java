package com.nnm.bot.warframe.persistent.official.pojo.dto.market;

import java.util.Map;

/** 市场成图按游戏路径索引，原图反查仅对唯一关联有效。 */
public record WarframeMarketArtDTO(Map<String, OfficialMarketFrameDTO> listings, Map<String, String> originals) {
}
