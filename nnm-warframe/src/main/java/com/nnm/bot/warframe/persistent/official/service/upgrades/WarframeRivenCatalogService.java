package com.nnm.bot.warframe.persistent.official.service.upgrades;

import com.nnm.bot.warframe.persistent.official.pojo.dto.record.WarframeOfficialRecordReadDTO;
import java.util.List;

/** 分析、禁用词条及类别查询共享的只读紫卡目录。 */
public interface WarframeRivenCatalogService {
    /** 已采纳的市场词条。 */
    List<WarframeOfficialRecordReadDTO> attributes();

    /** 已采纳的类别参数。 */
    List<WarframeOfficialRecordReadDTO> definitions();

    /** 已采纳的武器及其市场别名。 */
    List<WarframeOfficialRecordReadDTO> weapons();
}
