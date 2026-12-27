package com.nnm.bot.core.group.pojo.dto;

import com.nnm.bot.core.group.constant.FencingConstants.Effect;

/** 商店配置。新道具不传编号，更新携带读取时的版本。 */
public record FencingItemDTO(Long id, String name, String icon, Effect effect, int tier, int price, boolean enabled,
    long version) {
}
