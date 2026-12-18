package com.nnm.bot.warframe.runtime.service.market;

import com.nnm.bot.warframe.runtime.pojo.query.market.WarframeRankingQuery;
import com.nnm.bot.warframe.runtime.pojo.vo.market.WarframeRankingVO;

/** 发布 Warframe Market 成交摘要，并按分类生成市场和紫卡价格榜。 */
public interface WarframeRankingService {
    /** @param warframeRankingQuery 当前分类、页码和排序方向；@return 可展示的同口径排名。 */
    WarframeRankingVO ranking(WarframeRankingQuery warframeRankingQuery);

    /** 按已公布的统计窗口补齐缺失及过期的价格摘要。 */
    void refreshMarketPrices() throws InterruptedException;
}
