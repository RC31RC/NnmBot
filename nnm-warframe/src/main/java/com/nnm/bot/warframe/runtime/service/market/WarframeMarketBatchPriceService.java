package com.nnm.bot.warframe.runtime.service.market;

import com.nnm.bot.warframe.runtime.pojo.dto.market.WarframeMarketBatchResultDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.market.WarframeMarketScreenshotDTO;
import com.nnm.bot.warframe.runtime.pojo.query.market.WarframeMarketBatchPriceQuery;

/** 批量确认物品身份并查询市场成交参考价。 */
public interface WarframeMarketBatchPriceService {
    /**
     * 识别截图中的物品格，将跨行的标签拼回完整物品名称。
     *
     * @param screenshot 从渠道取得的图像字节
     * @return 按画面顺序得到的物品名称，重复出现的格子分别保留
     */
    WarframeMarketScreenshotDTO readScreenshot(byte[] screenshot);

    /**
     * 对明确可交易的物品取得成交行情，并保留未匹配和无统计的物品。
     *
     * @param warframeMarketBatchPriceQuery 用于查询的物品名称及识别出的标签
     * @return 待选商品，或按输入顺序组织的报价和满足条件的截图汇总
     */
    WarframeMarketBatchResultDTO quote(WarframeMarketBatchPriceQuery warframeMarketBatchPriceQuery);
}
