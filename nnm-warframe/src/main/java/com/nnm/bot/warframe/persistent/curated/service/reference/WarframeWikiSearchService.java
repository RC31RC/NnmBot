package com.nnm.bot.warframe.persistent.curated.service.reference;

import com.nnm.bot.warframe.persistent.curated.pojo.dto.reference.WarframeWikiPageDTO;
import java.util.List;

/** 从已采纳的 Warframe 资料中查找 Wiki 页面。 */
public interface WarframeWikiSearchService {
    /**
     * 检索页面候选，只有完整词没有结果时才尝试纠错和片段匹配。
     *
     * @param keyword 玩家输入的查询词
     * @return 按匹配度和稳定页名排序的候选，未匹配时为空
     */
    List<WarframeWikiPageDTO> search(String keyword);
}
