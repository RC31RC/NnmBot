package com.nnm.bot.warframe.runtime.service.riven;

import com.nnm.bot.warframe.runtime.pojo.query.riven.WarframeRivenInsightsQuery;
import com.nnm.bot.warframe.runtime.pojo.vo.riven.WarframeRivenInsightsVO.DpsVO;
import com.nnm.bot.warframe.runtime.pojo.vo.riven.WarframeRivenInsightsVO.MarketVO;
import java.util.Map;

/** 为已确定的紫卡结构补充市场和配装资料。 */
public interface WarframeRivenInsightsService {
    /**
     * 读取市场挂牌样本并计算热门词条和同属性报价。
     *
     * @param query 已确认的武器、布局和词条
     * @param names 官方属性编码到展示名
     * @return 市场数据或该区块不可用的原因
     */
    MarketVO market(WarframeRivenInsightsQuery query, Map<String, String> names);

    /**
     * 读取 WFSim 发布的同属性配装评分。
     *
     * @param query 已确认的具体武器与词条
     * @param names 官方属性编码到展示名
     * @return 配装参考或该区块不可用的原因
     */
    DpsVO dps(WarframeRivenInsightsQuery query, Map<String, String> names);
}
