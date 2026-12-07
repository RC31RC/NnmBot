package com.nnm.bot.warframe.runtime.constant;

import java.util.Arrays;
import java.util.List;

/** 市场商品存在多个交易规格时，价格榜固定使用可比较的一种规格。 */
public enum WarframeMarketRankingSubtype {
    INTACT("intact", "完整"),
    REGULAR("regular", "普通"),
    SMALL("small", "小型"),
    BASIC("basic", "基础"),
    CRAFTED("crafted", "成品"),
    UNREVEALED("unrevealed", "未开封");

    private final String code;
    private final String label;

    /** 将上游规格编码与榜单展示名称对应起来。 */
    WarframeMarketRankingSubtype(String code, String label) {
        this.code = code;
        this.label = label;
    }

    /** @return 对应市场成交统计的规格编码。 */
    public String code() {
        return code;
    }

    /** @return 价格榜展示名称。 */
    public String label() {
        return label;
    }

    /** @return 当前品类和目录允许的默认规格。无固定规格时返回空。 */
    public static WarframeMarketRankingSubtype standard(WarframeRankingCategory category, List<String> subtypes) {
        if (category == WarframeRankingCategory.RELIC)
            return INTACT;
        return Arrays.stream(values()).filter(variant -> subtypes.contains(variant.code)).findFirst().orElse(null);
    }
}
