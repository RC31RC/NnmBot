package com.nnm.bot.warframe.runtime.service.riven;

import com.nnm.bot.warframe.runtime.pojo.dto.riven.WarframeRivenSelectionDTO;
import com.nnm.bot.warframe.runtime.pojo.query.riven.WarframeRivenSpliceQuery;
import com.nnm.bot.warframe.runtime.pojo.vo.riven.WarframeRivenSpliceVO;

/** 通过已采纳的武器身份查找适用的裂罅融合配方和已发布的词条推荐。 */
public interface WarframeRivenSpliceService {
    /**
     * @param warframeRivenSpliceQuery 武器名称和目标卡型
     * @return 融合方向及参考，或待选择的不同武器族
     */
    WarframeRivenSelectionDTO<WarframeRivenSpliceVO> find(WarframeRivenSpliceQuery warframeRivenSpliceQuery);
}
