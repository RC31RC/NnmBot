package com.nnm.bot.warframe.runtime.service.riven;

import com.nnm.bot.warframe.runtime.pojo.vo.riven.WarframeRivenPriceTrendVO.HistoryVO;

/** 紫卡挂牌七日走势图的采样与读取。 */
public interface WarframeRivenPriceHistoryService {
    /**
     * 按需采集当天样本并返回最近七个日历日。
     *
     * @param slug 已确认的市场武器
     * @return 报价历史及其实际覆盖情况
     */
    HistoryVO find(String slug);

}
