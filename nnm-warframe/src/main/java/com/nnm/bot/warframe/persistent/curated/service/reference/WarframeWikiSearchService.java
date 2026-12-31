package com.nnm.bot.warframe.persistent.curated.service.reference;

import com.nnm.bot.warframe.persistent.curated.pojo.dto.reference.WarframeWikiPageDTO;
import java.util.List;

/** 在社区维护的本地页名映射中查找 Wiki 页面。 */
public interface WarframeWikiSearchService {
    /** 唯一页名对应的无歧义站内检索键，只供其他目录继续核对，不能直接确认物品身份。 */
    List<String> equivalentKeys(String searchKeyword);

    /** 只匹配受管的入口、正式页名和可落到正式页的社区别名，多项即歧义。 */
    List<String> findExactTitles(String searchKeyword);

    /**
     * 通过已核实的页名、查询名和社区别名匹配 Wiki 条目。
     *
     * @param searchKeyword 玩家输入的查询词
     * @return 稳定排序的正式页名，缺少受管映射时返回空列表
     */
    List<WarframeWikiPageDTO> search(String searchKeyword);
}
