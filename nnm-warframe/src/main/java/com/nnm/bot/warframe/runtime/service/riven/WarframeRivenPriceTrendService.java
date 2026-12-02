package com.nnm.bot.warframe.runtime.service.riven;

import com.nnm.bot.common.error.BusinessException;
import com.nnm.bot.warframe.runtime.pojo.vo.riven.WarframeRivenPriceTrendVO;

/** 查询紫卡低价区挂牌走势。 */
public interface WarframeRivenPriceTrendService {
    /**
     * 按拍卖武器身份查询紫卡低价区价格，历史缺失的日期留空。
     *
     * @param input 武器名称、社区别名或拍卖 slug
     * @return 同一武器的价格视图和数据可用性说明
     * @throws BusinessException 拍卖目录不可用、无匹配或匹配到多个武器
     */
    WarframeRivenPriceTrendVO find(String input);
}
