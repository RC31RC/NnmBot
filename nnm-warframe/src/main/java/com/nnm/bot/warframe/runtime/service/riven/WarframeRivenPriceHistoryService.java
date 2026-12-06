package com.nnm.bot.warframe.runtime.service.riven;

import com.nnm.bot.warframe.runtime.pojo.dto.riven.WarframeRivenPriceDayDTO;
import com.nnm.bot.warframe.runtime.pojo.vo.riven.WarframeRivenPriceTrendVO.HistoryVO;
import java.time.LocalDate;
import java.util.Optional;

/** 紫卡挂牌七日走势图的采样与读取。 */
public interface WarframeRivenPriceHistoryService {
    /**
     * 读取最近一次采样及此前六个日历日的低价样本。
     *
     * @param slug 已确认的市场武器
     * @return 报价历史及其实际覆盖情况
     */
    HistoryVO find(String slug);

    /**
     * 后台从公开一口价采样当日低价中位数。
     *
     * @param slug 市场武器族
     * @param day 快照所属的北京时间日期
     * @return 有效响应的样本；请求或日期校验失败时为空
     */
    Optional<WarframeRivenPriceDayDTO> capture(String slug, LocalDate day);
}
