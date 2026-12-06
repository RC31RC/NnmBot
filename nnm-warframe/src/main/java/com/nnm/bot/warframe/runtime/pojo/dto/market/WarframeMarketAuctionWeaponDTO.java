package com.nnm.bot.warframe.runtime.pojo.dto.market;

import cn.hutool.core.text.CharSequenceUtil;

/** 拍卖武器匹配需要的市场身份、官方路径与显示名称。 */
public record WarframeMarketAuctionWeaponDTO(String slug, String gameRef, String nameEn, String nameZh) {
    /** @return 中文名称优先，其次使用英文名称。 */
    public String displayName() {
        return CharSequenceUtil.blankToDefault(nameZh, nameEn);
    }
}
