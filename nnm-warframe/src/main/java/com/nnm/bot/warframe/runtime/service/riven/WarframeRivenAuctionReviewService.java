package com.nnm.bot.warframe.runtime.service.riven;

import com.nnm.bot.warframe.runtime.pojo.dto.market.WarframeMarketAuctionPageDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.market.WarframeRivenAuctionParseDTO.ResolvedDTO;
import com.nnm.bot.warframe.runtime.pojo.vo.market.WarframeMarketAuctionVO.AuctionReviewVO;
import java.util.Map;

/** 使用紫卡分析的区间规则复核已确认武器的挂牌词条。 */
public interface WarframeRivenAuctionReviewService {
    /** @return 按订单 ID 对应的词条数值和参考评级。 */
    Map<String, AuctionReviewVO> review(ResolvedDTO selection, WarframeMarketAuctionPageDTO page);
}
