package com.nnm.bot.warframe.persistent.official.service.reference;

import com.nnm.bot.warframe.persistent.official.pojo.dto.world.WarframeOfficialRegionDTO;
import java.util.Collection;
import java.util.List;
import java.util.Map;

/** 社区资料与战绩统计核验正式数据，避免读取正在异步刷新的命令缓存。 */
public interface WarframeOfficialReferenceReviewService {
    /** 按小写奖池键返回有奖励的官方池名。 */
    Map<String, String> rewardPoolNames(Collection<String> keys);

    /** 返回批量核对战绩节点所需的星图资料。 */
    List<WarframeOfficialRegionDTO> regions();
}
