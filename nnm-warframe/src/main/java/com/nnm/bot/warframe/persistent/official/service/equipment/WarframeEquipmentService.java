package com.nnm.bot.warframe.persistent.official.service.equipment;

import com.nnm.bot.warframe.constant.WarframeCommandCatalog.Category;
import com.nnm.bot.warframe.persistent.official.pojo.vo.equipment.WarframeEquipmentVO;
import java.util.List;

public interface WarframeEquipmentService {
    /**
     * 按给定业务条件查询战甲及武器资料。
     *
     * @param dataset 本次操作所属的数据文件或社区资料类型。
     * @param keyword 筛选使用的关键词。
     * @return 单个战甲或武器的展示条目组成的列表。
     */
    List<WarframeEquipmentVO.EntryVO> find(Category dataset, String keyword);
}
