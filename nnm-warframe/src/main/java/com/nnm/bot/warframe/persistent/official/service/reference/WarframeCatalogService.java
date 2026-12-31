package com.nnm.bot.warframe.persistent.official.service.reference;

import com.nnm.bot.common.response.PageResult;
import com.nnm.bot.warframe.persistent.official.pojo.query.reference.WarframeCatalogQuery;
import com.nnm.bot.warframe.persistent.official.pojo.vo.reference.WarframeCatalogVO.DropVO;

/** 向资料命令提供本地已采纳资料的分页查询。 */
public interface WarframeCatalogService {
    /** 返回指定资料视图的展示记录，不向调用方暴露受管实体。 */
    PageResult<?> lookup(WarframeCatalogQuery warframeCatalogQuery);

    /** 按视图从物品反查来源或从来源查奖励，保留条件和两层概率。 */
    PageResult<DropVO> drops(WarframeCatalogQuery warframeCatalogQuery);
}
