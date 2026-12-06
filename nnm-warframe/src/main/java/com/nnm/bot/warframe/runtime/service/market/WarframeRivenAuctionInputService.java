package com.nnm.bot.warframe.runtime.service.market;

import com.nnm.bot.warframe.runtime.pojo.dto.market.WarframeMarketAuctionWeaponDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.market.WarframeRivenAuctionParseDTO;
import java.util.List;

/** 从命令词段与拍卖武器目录解析紫卡筛选条件。 */
public interface WarframeRivenAuctionInputService {
    /**
     * 先确认武器，再按照已采纳的定义解析和校验正负词条。
     *
     * @param tokens 由命令拆出的武器名和筛选词段，已移除页码
     * @param weapons 当前紫卡拍卖武器目录
     * @return 已确认的查询条件、并列武器候选或输入错误
     */
    WarframeRivenAuctionParseDTO parse(List<String> tokens, List<WarframeMarketAuctionWeaponDTO> weapons);
}
