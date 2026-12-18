package com.nnm.bot.warframe.runtime.service.riven;

import com.nnm.bot.warframe.runtime.pojo.query.riven.WarframeRivenSpliceQuery;
import com.nnm.bot.warframe.runtime.pojo.vo.riven.WarframeRivenSpliceVO;

/** 通过已采纳的武器身份查找适用的裂罅融合配方和已发布的词条推荐。 */
public interface WarframeRivenSpliceService {
    /**
     * @param warframeRivenSpliceQuery 武器名称和目标卡型
     * @return 该武器的全部适用融合方向和当前可用的市场与 DPS 参考
     */
    WarframeRivenSpliceVO find(WarframeRivenSpliceQuery warframeRivenSpliceQuery);
}
