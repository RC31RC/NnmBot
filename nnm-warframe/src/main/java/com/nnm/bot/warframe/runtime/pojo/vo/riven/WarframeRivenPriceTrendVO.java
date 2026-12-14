package com.nnm.bot.warframe.runtime.pojo.vo.riven;

import com.nnm.bot.warframe.runtime.pojo.vo.market.WarframePricePointVO;
import java.math.BigDecimal;
import java.util.List;

/** 不限洗练次数的紫卡七日低价区挂牌走势。 */
public record WarframeRivenPriceTrendVO(String weaponName, String weaponEnglishName, String marketSlug, String iconUrl,
    String description, BigDecimal disposition, HistoryVO history) {

    /** 只汇总有效采样日，不推算缺失日期。 */
    public record HistoryVO(String platform, int daysWithData, int todaySamples, BigDecimal today,
        BigDecimal weeklyAverage, BigDecimal maximum, BigDecimal minimum, List<WarframePricePointVO> points,
        boolean todayPending) {
    }
}
