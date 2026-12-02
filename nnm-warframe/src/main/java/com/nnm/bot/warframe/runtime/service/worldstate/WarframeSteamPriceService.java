package com.nnm.bot.warframe.runtime.service.worldstate;

import java.math.BigDecimal;
import java.util.Map;

/** 独立刷新 Steam TennoGen 国区价格并提供进程内的有效报价。 */
public interface WarframeSteamPriceService {
    /** 刷新到期目录。失败时保留之前的完整快照直至过期。 */
    void refreshIfDue();

    /**
     * 按已采纳的官方英文名称查找 Steam 上唯一匹配的商品报价。
     *
     * @param officialNames 原始 Warframe 物品路径到官方英文名称的映射
     * @return 按原始路径索引的 Steam 国区报价，无匹配的物品不入结果
     */
    Map<String, BigDecimal> prices(Map<String, String> officialNames);
}
