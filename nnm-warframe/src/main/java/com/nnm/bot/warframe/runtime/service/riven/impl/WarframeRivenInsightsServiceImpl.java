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
    private WarframeRivenMarketGuidance marketGuidance;
    /** WFSim 同武器榜单与词条组合对比。 */
    @Resource
    private WarframeRivenDpsGuidance dpsGuidance;

    /**
     * 返回{@code references}。
     *
     * @param query 查询
     * @param names 名称集合
     * @return Warframe紫卡{@code References}
     */
    @Override
    public WarframeRivenReferencesVO references(WarframeRivenInsightsQuery query, Map<String, String> names) {
        if (CharSequenceUtil.isBlank(query.weaponEnglishName()))
            return new WarframeRivenReferencesVO(null, null);
        return new WarframeRivenReferencesVO(marketGuidance.guidance(query, names), dpsGuidance.dps(query, names));
    }
}
