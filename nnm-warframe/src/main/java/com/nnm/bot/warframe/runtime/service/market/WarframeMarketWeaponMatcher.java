package com.nnm.bot.warframe.runtime.service.market;

import com.nnm.bot.warframe.runtime.pojo.dto.market.WarframeMarketItemDTO;
import java.util.List;

/** 在市场拍卖目录内确认武器身份，供紫卡挂单与周成交查询复用。 */
public interface WarframeMarketWeaponMatcher {
    /**
     * 优先匹配输入的完整名称或 slug，再匹配已采纳别名；保留同等级的全部候选。
     *
     * @param input 玩家输入的武器名称、别名或 slug
     * @param weapons 当前拍卖类别的市场目录
     * @param exactOnly 是否只做精确匹配；关闭时允许至少两个字符的包含匹配
     * @return 最优匹配阶段的候选，按 slug 排序
     */
    List<WarframeMarketItemDTO> match(String input, List<WarframeMarketItemDTO> weapons, boolean exactOnly);
}
