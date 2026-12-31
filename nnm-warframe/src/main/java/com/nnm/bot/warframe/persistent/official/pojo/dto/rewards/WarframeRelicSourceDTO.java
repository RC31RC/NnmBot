package com.nnm.bot.warframe.persistent.official.pojo.dto.rewards;

import java.math.BigDecimal;

/** 单个奖励与遗物的轻量关联。精炼只影响概率，不作为反查分组维度。 */
public record WarframeRelicSourceDTO(Long relicId, String relicName, String itemKey, String rewardName, String iconUrl,
    String rarity, BigDecimal vaultedAt) {
}
