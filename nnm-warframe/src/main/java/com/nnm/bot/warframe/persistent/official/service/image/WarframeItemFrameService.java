package com.nnm.bot.warframe.persistent.official.service.image;

import com.nnm.bot.warframe.persistent.official.pojo.dto.market.WarframeMarketArtDTO;
import com.nnm.bot.warframe.persistent.official.pojo.dto.record.WarframeOfficialRecordReadDTO;
import com.nnm.bot.warframe.persistent.official.pojo.dto.upgrades.OfficialItemFrameDTO;
import java.util.List;
import java.util.Map;

/** 读取已采纳的卡面素材，代替渲染器访问持久化结构。 */
public interface WarframeItemFrameService {
    /** 按原图返回所有已启用的赋能版本。 */
    Map<String, List<OfficialItemFrameDTO>> arcaneFrames();

    /** 按原图返回所有已启用的 MOD 版本。 */
    Map<String, List<OfficialItemFrameDTO>> modFrames();

    /** 读取唯一关联的交易版本及其原图索引。 */
    WarframeMarketArtDTO marketFrames();

    /** 批量读取缺少成图的 MOD 详情。 */
    Map<String, WarframeOfficialRecordReadDTO> modDetails(List<String> keys);
}
