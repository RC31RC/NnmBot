package com.nnm.bot.warframe.runtime.service.market;

import com.nnm.bot.warframe.runtime.pojo.dto.market.WarframeMarketAuctionWeaponDTO;
import com.nnm.bot.warframe.runtime.constant.WarframeMarketConstants.WeaponNameMatch;
import java.util.List;

/** 在当前拍卖目录内确认武器身份，供紫卡和玄骸命令复用。 */
public interface WarframeMarketWeaponMatcher {
    /**
     * 优先匹配完整名称、slug 和受管别名，然后匹配片段或高置信错字。
     *
     * @param input 玩家输入的武器名称、别名或 slug
     * @param weapons 当前拍卖类别的市场目录
     * @param mode 紫卡完整阶段允许武器族核实，片段及纠错阶段只在传入目录内匹配
     * @return 最优阶段的候选，纠错时保留分数接近的候选
     */
    List<WarframeMarketAuctionWeaponDTO> match(String input, List<WarframeMarketAuctionWeaponDTO> weapons,
        WeaponNameMatch mode);
}
