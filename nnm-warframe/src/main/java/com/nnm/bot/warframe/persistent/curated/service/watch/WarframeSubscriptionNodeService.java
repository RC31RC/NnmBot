package com.nnm.bot.warframe.persistent.curated.service.watch;

import com.nnm.bot.warframe.persistent.curated.pojo.dto.watch.WarframeSubscriptionNodeDTO;
import com.nnm.bot.warframe.persistent.curated.constant.WarframeSubscriptionTopic;
import com.nnm.bot.warframe.persistent.curated.constant.WarframeSubscriptionTopic.FissureMode;
import java.util.List;

/** 为订阅选择器提供可按任务筛选的星图。 */
public interface WarframeSubscriptionNodeService {
    /** 按当前快照的类别和纪元筛选节点。 */
    List<WarframeSubscriptionNodeDTO> activeNodes(FissureMode mode, String tier);

    /** 返回当前星图版本的只读选项。 */
    List<WarframeSubscriptionNodeDTO> nodes();

    /** 按官方区域筛出赏金节点，包含非当前轮换的候选。 */
    List<WarframeSubscriptionNodeDTO> bountyNodes(WarframeSubscriptionTopic topic);
}
