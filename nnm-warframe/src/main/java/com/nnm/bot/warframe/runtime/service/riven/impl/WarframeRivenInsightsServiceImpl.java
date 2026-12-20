package com.nnm.bot.warframe.runtime.service.riven.impl;

import cn.hutool.core.text.CharSequenceUtil;
import com.nnm.bot.warframe.runtime.pojo.query.riven.WarframeRivenInsightsQuery;
import com.nnm.bot.warframe.runtime.pojo.vo.riven.WarframeRivenReferencesVO;
import com.nnm.bot.warframe.runtime.service.riven.WarframeRivenInsightsService;
import jakarta.annotation.Resource;
import java.util.Map;
import org.springframework.stereotype.Service;

/** 读取后台最近成功发布的市场榜和 WFSim 推荐。 */
@Service
public class WarframeRivenInsightsServiceImpl implements WarframeRivenInsightsService {
    /** WM 高价挂牌计算结果。 */
    @Resource
    private WarframeRivenMarketGuidance warframeRivenMarketGuidance;
    /** WFSim 代表变体的第一名。 */
    @Resource
    private WarframeRivenDpsGuidance warframeRivenDpsGuidance;

    /**
     * 返回{@code references}。
     *
     * @param warframeRivenInsightsQuery 查询
     * @param dpsRepresentativeName 同一武器族共用的 WFSim 武器名称
     * @param names 名称集合
     * @return Warframe紫卡{@code References}
     */
    @Override
    public WarframeRivenReferencesVO references(WarframeRivenInsightsQuery warframeRivenInsightsQuery,
        String dpsRepresentativeName, Map<String, String> names) {
        if (CharSequenceUtil.isBlank(warframeRivenInsightsQuery.weaponEnglishName()))
            return new WarframeRivenReferencesVO(null, null);
        return new WarframeRivenReferencesVO(warframeRivenMarketGuidance.guidance(warframeRivenInsightsQuery, names),
            warframeRivenDpsGuidance.dps(dpsRepresentativeName, warframeRivenInsightsQuery.statType(), names));
    }
}
