package com.nnm.bot.warframe.runtime.service.market;

import com.nnm.bot.warframe.runtime.pojo.vo.market.WarframeDucatRankingVO;
import com.nnm.bot.warframe.runtime.pojo.vo.market.WarframeDucatRankingVO.ItemVO;
import java.util.Map;
import com.nnm.bot.warframe.persistent.official.pojo.dto.rewards.WarframeRelicDetailsDTO.RewardDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.market.WarframeRelicQuoteDTO;
import java.util.Optional;
import java.util.List;

public interface WarframeMarketDucatsService {
    /**
     * 按业务规则生成成交统计排行。
     *
     * @param gold 金档。
     * @param keyword 筛选使用的关键词。
     * @param page 从一开始的页码。
     * @return 匹配的业务结果；没有有效数据时为空。
     */
    Optional<WarframeDucatRankingVO> ranking(boolean gold, String keyword, int page);

    /** @return 上一日批量成交快照，以 Market 商品 ID 为键 */
    Map<String, ItemVO> dailyQuotes();

    /** 根据当前页奖励的官方市场标识批量关联单件价格，不按名称猜测商品。 */
    Map<RewardDTO, WarframeRelicQuoteDTO> relicQuotes(List<RewardDTO> rewards);
}
