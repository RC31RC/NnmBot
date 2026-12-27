package com.nnm.bot.warframe.persistent.official.service.reference;

import com.nnm.bot.common.response.PageResult;
import com.nnm.bot.warframe.persistent.curated.pojo.query.reference.WarframeWikiQuery;
import com.nnm.bot.warframe.persistent.official.pojo.vo.reference.WarframeCatalogVO.DropVO;

/** 向 Wiki 命令提供本地已采纳资料的分页查询。 */
public interface WarframeCatalogService {
    /** 返回指定资料视图的展示记录，不向调用方暴露受管实体。 */
    PageResult<?> lookup(WarframeWikiQuery warframeWikiQuery);

    /** 按物品中英文名称反查来源，区分来源概率与物品概率。 */
    PageResult<DropVO> drops(String keyword, int page);
}
