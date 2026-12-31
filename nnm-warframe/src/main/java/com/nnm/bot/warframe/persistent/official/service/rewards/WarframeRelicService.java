package com.nnm.bot.warframe.persistent.official.service.rewards;

import com.nnm.bot.warframe.persistent.official.pojo.dto.rewards.WarframeRelicDetailsDTO;
import com.nnm.bot.warframe.persistent.official.pojo.dto.rewards.WarframeRelicSourcesDTO;
import java.util.List;

/** 按遗物查奖池，或按装备和部件反查遗物。 */
public interface WarframeRelicService {

    /** 解析社区别名并从同一奖励行反查来源，完整遗物编号及无奖励命中时返回空结果。 */
    WarframeRelicSourcesDTO findRewardSources(String keyword);

    /**
     * 按名称或奖励关键词查询遗物及各精炼等级的奖励详情。
     *
     * @param keyword 筛选使用的关键词。
     * @return 按当前条件筛选或转换后的数据集合。
     */
    List<WarframeRelicDetailsDTO> findDetails(String keyword);
}
