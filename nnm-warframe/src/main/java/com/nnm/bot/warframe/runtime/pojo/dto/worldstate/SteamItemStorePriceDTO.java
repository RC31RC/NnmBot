package com.nnm.bot.warframe.runtime.pojo.dto.worldstate;

import java.math.BigDecimal;

/** Steam TennoGen 商品定义的英文名称及当次国区报价，金额单位为元。 */
public record SteamItemStorePriceDTO(String name, BigDecimal cny) {
}
