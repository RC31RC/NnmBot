package com.nnm.bot.warframe.persistent.official.service.reference;

import com.nnm.bot.warframe.persistent.official.pojo.dto.reference.DropSourceNameDTO;
import com.nnm.bot.warframe.persistent.official.pojo.vo.reference.WarframeTranslationCommandVO;
import java.util.Collection;
import java.util.Map;

/** 读取已采纳语言字典的译名及同键族说明。 */
public interface WarframeTranslationService {
    /** 按本页掉落来源批量查询，缺失或双语重名时不返回说明。 */
    Map<DropSourceNameDTO, String> dropSourceDescriptions(Collection<DropSourceNameDTO> sources);

    /**
     * 按关键词查询已采纳的官方译名。
     *
     * @param keyword 筛选使用的关键词。
     * @return 查询资料的命令展示内容。
     */
    WarframeTranslationCommandVO translations(String keyword);
}
