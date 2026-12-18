package com.nnm.bot.warframe.persistent.official.pojo.dto.market;

/** 交易目录关联的游戏记录，用于区分同名同图的不同等级版本。 */
public record OfficialMarketFrameDTO(String gameRef, String iconUrl, String gameItemIconUrl) {
}
