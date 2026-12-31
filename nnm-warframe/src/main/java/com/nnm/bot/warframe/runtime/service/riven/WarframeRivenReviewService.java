package com.nnm.bot.warframe.runtime.service.riven;

import com.nnm.bot.warframe.runtime.pojo.dto.riven.WarframeRivenReviewBasisDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.riven.WarframeRivenReviewBasisDTO.FamilyDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.riven.WarframeRivenReviewDTO;
import java.util.Map;

/** 已授权的市场榜维护，独立于市场同步和配装计算。 */
public interface WarframeRivenReviewService {
    /** 按市场族合并中英文名称，供任务固定目标和去重。 */
    Map<String, FamilyDTO> catalog();

    /** 已通过融合命令查询的武器族及其独立 WM 依据。 */
    WarframeRivenReviewBasisDTO basis(String slug);

    /** 仅接收明确匹配的家族和合法词条，返回实际写入的市场族。 */
    String publish(WarframeRivenReviewDTO review);
}
