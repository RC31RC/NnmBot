package com.nnm.bot.warframe.runtime.rawdata.rotation;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;

/** 公开表格的有期观测，物品身份和数量仍须由业务目录核对。 */
public record WikiRotationRawData(Instant expiry, Map<Integer, Floor> floors, List<Reward> offers,
    String batch, List<Bonus> bonuses) {
    /** 同一层的两种难度可分别缺报。 */
    public record Floor(Reward normal, Reward steelPath) {
    }

    /** 物品名及单元格内明确的数量。 */
    public record Reward(String name, int count) {
    }

    /** 四日商人商品名、元素和百分比。 */
    public record Bonus(String name, String element, BigDecimal percent) {
    }
}
