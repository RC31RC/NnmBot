package com.nnm.bot.warframe.persistent.curated.service.worldstate;

import com.nnm.bot.warframe.persistent.curated.constant.WarframeCircuitRotationTrack;
import com.nnm.bot.warframe.persistent.curated.pojo.dto.worldstate.WarframeCircuitWeekDTO;
import com.nnm.bot.warframe.persistent.curated.pojo.vo.worldstate.WarframeCircuitWeekVO;
import com.nnm.bot.warframe.persistent.curated.pojo.vo.worldstate.WarframeCircuitWeekVO.ChoiceVO;
import com.nnm.bot.warframe.runtime.pojo.dto.worldstate.WorldStateDTO.CircuitChoiceDTO;
import java.util.List;

/** 维护社区回廊轮换并与官方当前周校对。 */
public interface WarframeCircuitRotationService {
    /** @return 当前受管循环及能从官方本周确认的日期。 */
    List<WarframeCircuitWeekVO> timeline();

    /** @return 本周唯一对齐后的下一周物品键，配置或轮次无法确认时为空。 */
    List<String> nextItems(WarframeCircuitRotationTrack track, CircuitChoiceDTO current);

    /** @return 与关键词匹配的已采纳战甲或武器，可用于选择轮换奖励。 */
    List<ChoiceVO> choices(WarframeCircuitRotationTrack track, String keyword);

    /** 写入一周配置，更新时拒绝过期版本。 */
    void save(WarframeCircuitWeekDTO warframeCircuitWeekDTO);
}
