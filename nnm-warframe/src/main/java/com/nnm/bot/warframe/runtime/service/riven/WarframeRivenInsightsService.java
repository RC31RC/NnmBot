package com.nnm.bot.warframe.runtime.service.riven;

import com.nnm.bot.warframe.runtime.pojo.query.riven.WarframeRivenInsightsQuery;
import com.nnm.bot.warframe.runtime.pojo.vo.riven.WarframeRivenReferencesVO;
import java.util.Map;

/** 为已确定的紫卡结构读取最近发布的市场热门词条和 WFSim 推荐。 */
public interface WarframeRivenInsightsService {
    /**
     * 读取各来源最近成功发布的参考资料。
     *
     * @param query 已确认的武器和词条组合
     * @param dpsRepresentativeName 同一武器族共用的 WFSim 武器名称
     * @param names 官方词条编码及中文名称
     * @return 已就绪的市场与 WFSim 参考
     */
    WarframeRivenReferencesVO references(WarframeRivenInsightsQuery query, String dpsRepresentativeName,
        Map<String, String> names);
}
