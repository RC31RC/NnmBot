package com.nnm.bot.warframe.persistent.official.pojo.dto.upgrades;

/** 仅投影卡面身份和稀有度，避免为渲染加载所有等级及词条。 */
public record OfficialItemFrameDTO(String iconUrl, String rarity, String localizedName, String officialName,
    String bkey) {
}
