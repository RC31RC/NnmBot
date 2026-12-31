package com.nnm.bot.warframe.runtime.service.worldstate;

import com.nnm.bot.common.error.BusinessException;
import com.nnm.bot.warframe.runtime.ocr.WarframeRotationScreenshot;
import com.nnm.bot.warframe.runtime.pojo.dto.worldstate.DescendiaBatchDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.worldstate.DescendiaEntryDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.worldstate.DescendiaRefreshDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.worldstate.DescendiaRewardSelectionDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.worldstate.RotationProposalDTO;
import com.nnm.bot.warframe.runtime.pojo.dto.worldstate.WorldStateDTO;
import com.nnm.bot.warframe.runtime.pojo.vo.worldstate.WarframeWorldStateCommandVO;
import java.util.List;
import java.util.Map;

/** 沉沦之地快照、楼层资料与本周人工确认的统一入口。 */
public interface WarframeDescendiaService {
    /**
     * @param state 当前世界状态快照。
     * @return 供命令和管理端复用的本周楼层与奖励。
     */
    WarframeWorldStateCommandVO project(WorldStateDTO state);

    /** 检查已发布的 Wiki 版本，按当前有效周汇总实际可用的奖励。 */
    DescendiaRefreshDTO refreshReports();

    /** 按真实挑战给出本周缺报的非固定奖池，名称和每份数量来自本地目录。 */
    Map<String, List<String>> missingRewardOptions();

    /** 一次读取本周奖池并核对全部候选，日期为本轮 UTC 周一。 */
    RotationProposalDTO<DescendiaBatchDTO> prepareMissingRewards(String monday, List<DescendiaEntryDTO> entries);

    /** 复核同一周的所有候选后原子补齐。 */
    void confirmMissingRewards(DescendiaBatchDTO batch);

    /** 只接受指定难度、楼层奖池中唯一匹配的奖励名称。 */
    RotationProposalDTO<DescendiaRewardSelectionDTO> prepareMissingReward(int floor, String difficulty,
        String rewardName);

    /** 只匹配指定难度和楼层中的唯一候选，截图不能更改目标。 */
    RotationProposalDTO<DescendiaRewardSelectionDTO> prepareRewardFromScreenshot(int floor, String difficulty,
        WarframeRotationScreenshot screenshot);

    /** 本人确认后重新验证周次和候选。若已有人维护该位置则拒绝覆盖。 */
    void confirmMissingReward(DescendiaRewardSelectionDTO selection);

    /**
     * @param selection 当前周的楼层、难度与候选奖励身份。
     * @throws BusinessException 周次已变更或候选已不可用时拒绝写入。
     */
    void confirm(DescendiaRewardSelectionDTO selection);
}
