package com.nnm.bot.admin.pojo.vo.bot.fencing;

import com.nnm.bot.core.group.constant.FencingConstants.Effect;
import com.nnm.bot.core.group.pojo.dto.FencingItemDTO;

/** 管理端的道具配置和乐观锁版本。 */
public record FencingItemVO(Long id, String name, String icon, Effect effect, int tier, int price, boolean enabled,
    long version) {
    /** 从游戏商店读取投影。 */
    public static FencingItemVO from(FencingItemDTO item) {
        return new FencingItemVO(item.id(), item.name(), item.icon(), item.effect(), item.tier(), item.price(),
            item.enabled(), item.version());
    }
}
