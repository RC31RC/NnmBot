package com.nnm.bot.warframe.persistent.official.pojo.dto.rewards;

import java.util.List;

/** 按查询目标归集全部命中部件。同一物品的多个部件一起展示，只有不同查询目标才进入 choices。 */
public record WarframeRelicSourcesDTO(String target, List<PartDTO> parts, int relicCount, List<String> choices) {

    /** 同一物品的所有来源，保留各枚遗物上实际的稀有度和入库信息。 */
    public record PartDTO(String rewardName, String iconUrl, List<WarframeRelicSourceDTO> sources) {
    }
}
