package com.nnm.bot.warframe.runtime.service.market;

import com.nnm.bot.warframe.runtime.pojo.query.market.WarframeMarketProductTrendQuery;
import com.nnm.bot.warframe.runtime.pojo.vo.market.WarframeMarketProductTrendVO;
import java.util.Optional;

/** 使用已关闭交易计算商品走势。 */
public interface WarframeMarketProductTrendService {
    /**
     * 查询同一商品等级的成交摘要及曲线。
     *
     * @param warframeMarketProductTrendQuery 已解析的市场商品、时间窗及等级
     * @return 可用的统计，市场缺失时为空
     */
    Optional<WarframeMarketProductTrendVO> find(WarframeMarketProductTrendQuery warframeMarketProductTrendQuery);
}
