package com.nnm.bot.warframe.runtime.service.market.impl;

import com.nnm.bot.warframe.runtime.pojo.dto.market.MarketStatisticDTO;
import java.math.BigDecimal;
import java.util.Comparator;
import java.util.List;

/** 市场趋势与批量估价共用的成交量加权算法。 */
final class MarketPriceStatistics {
    private MarketPriceStatistics() {}

    /** 按价格升序累加成交量，偶数样本取较低的中位价。 */
    static BigDecimal weightedMedian(List<MarketStatisticDTO> rows, long count) {
        long seen = 0;
        for (MarketStatisticDTO row : rows.stream().sorted(Comparator.comparing(MarketStatisticDTO::median)).toList()) {
            seen += row.volume();
            if (seen >= (count + 1) / 2)
                return row.median();
        }
        return null;
    }
}
