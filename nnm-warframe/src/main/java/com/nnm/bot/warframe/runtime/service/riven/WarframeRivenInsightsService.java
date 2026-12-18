package com.nnm.bot.warframe.runtime.service.riven;

import com.nnm.bot.warframe.runtime.pojo.query.riven.WarframeRivenInsightsQuery;
import com.nnm.bot.warframe.runtime.pojo.vo.riven.WarframeRivenReferencesVO;
import java.util.Map;

/** 按确认的武器身份读取最近发布的市场热门词条和 WFSim 推荐。 */
public interface WarframeRivenInsightsService {
    /**
     * 读取各来源最近成功发布的参考资料。
     *
     * @param warframeRivenInsightsQuery 已确认的武器、参数类别、市场族及推荐变体
     * @param dpsRepresentativeName 同一武器族共用的 WFSim 武器名称
     * @param names 官方词条编码及中文名称
     * @return 已就绪的市场与 WFSim 参考
     */
    WarframeRivenReferencesVO references(WarframeRivenInsightsQuery warframeRivenInsightsQuery,
        String dpsRepresentativeName, Map<String, String> names);
}
