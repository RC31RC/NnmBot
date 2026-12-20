package com.nnm.bot.warframe.runtime.service.worldstate;

import com.nnm.bot.warframe.runtime.pojo.vo.vendor.AcrithisCardVO;
import com.nnm.bot.warframe.runtime.pojo.vo.worldstate.WarframeWeeklyRewardsVO;

/** 汇总各轮换来源在查询时仍有效的奖项。 */
public interface WarframeWeeklyRewardsService {
    /** 按本周已确认的言录使商品批量补图，不展开全部候选。 */
    AcrithisCardVO acrithisCard();

    /** 缺报的分组不返回，其他分组仍可独立展示。 */
    WarframeWeeklyRewardsVO current();
}
