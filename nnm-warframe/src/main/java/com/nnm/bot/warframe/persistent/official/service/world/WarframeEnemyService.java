package com.nnm.bot.warframe.persistent.official.service.world;

import com.nnm.bot.warframe.persistent.official.constant.WarframeCatalogConstants.EnemySection;
import com.nnm.bot.warframe.persistent.official.pojo.vo.world.WarframeEnemyVO;

public interface WarframeEnemyService {
    /**
     * 按查询条件筛选敌人资料并返回分页结果。
     *
     * @param keyword 筛选使用的关键词。
     * @param section 分区。
     * @param page 从一开始的页码。
     * @return 敌人资料的分页视图。
     */
    WarframeEnemyVO query(String keyword, EnemySection section, int page);
}
