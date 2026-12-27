package com.nnm.bot.core.group.pojo.dto;

import com.nnm.bot.core.group.constant.FencingConstants.Effect;

/** 合并同一编号和规格的未使用道具。 */
public record FencingStockDTO(long itemId, String name, String icon, Effect effect, int tier, long quantity) {
    /** 更新数量时保留入包时的规格。 */
    public FencingStockDTO withQuantity(long count) {
        return new FencingStockDTO(itemId, name, icon, effect, tier, count);
    }
}
