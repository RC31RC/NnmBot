package com.nnm.bot.warframe.persistent.curated.constant;

import com.nnm.bot.warframe.persistent.official.constant.WarframeOfficialDataDomain;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

/** 两条独立循环，使用各自的官方物品域及当前轮换协议代码。 */
@Getter
@RequiredArgsConstructor
public enum WarframeCircuitRotationTrack {
    NORMAL(WarframeOfficialDataDomain.WARFRAME, "EXC_NORMAL"),
    HARD(WarframeOfficialDataDomain.WEAPON, "EXC_HARD");

    private final WarframeOfficialDataDomain itemDomain;
    private final String category;

    /** 匹配普通或钢铁轨道的协议分类码。 */
    public boolean acceptsCategory(String value) {
        return category.equalsIgnoreCase(value) || name().equalsIgnoreCase(value);
    }
}
