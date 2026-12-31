package com.nnm.bot.warframe.persistent.official.repository.rewards.custom;

import com.nnm.bot.warframe.persistent.official.pojo.dto.rewards.WarframeRelicSourceDTO;
import java.util.List;

/** 遗物根记录优先级筛选和跨精炼的奖励反查。 */
public interface OfficialRelicRepositoryCustom {

    /** 同名或近分时一次核对所有候选的来源，保留原顺序，不加载奖励详情。 */
    List<String> findRewardTargets(List<String> candidates);

    /** 所有词必须命中同一奖励行的可读名称，不通过内部路径或掉落地点推断部件。 */
    List<WarframeRelicSourceDTO> findRewardSources(List<String> terms);

    /**
     * 从本地遗物主表筛出可能匹配名称、奖励或获取地点的优先记录。
     *
     * @param keyword 命令查询词；为空时返回全部启用的优先遗物主记录。
     * @return 已按自维护优先规则排除被覆盖官方记录的主键列表。
     */
    List<Long> findPreferredRelicIds(String keyword);
}
