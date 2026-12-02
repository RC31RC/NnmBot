package com.nnm.bot.warframe.runtime.pojo.vo.market;

import com.nnm.bot.warframe.runtime.constant.WarframeMarketConstants.TrendWindow;
import java.math.BigDecimal;
import java.util.List;

/** 普通商品成交摘要及所选时间窗的曲线。 */
public record WarframeMarketProductTrendVO(String name, String description, String iconUrl, String platform,
    Integer rank, TrendWindow window, SummaryVO hours48, SummaryVO days90, List<WarframePricePointVO> points) {

    /** 成交额及中位价由交易统计桶估算，界面明确标识其口径。 */
    public record SummaryVO(long volume, BigDecimal turnover, BigDecimal average, BigDecimal median) {
    }
}
