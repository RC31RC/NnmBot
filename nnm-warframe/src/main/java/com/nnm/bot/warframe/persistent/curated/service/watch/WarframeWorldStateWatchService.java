package com.nnm.bot.warframe.persistent.curated.service.watch;

import java.util.List;
import com.nnm.bot.warframe.persistent.curated.constant.WarframeSubscriptionTopic;
import com.nnm.bot.warframe.runtime.pojo.dto.worldstate.WorldStateDTO;

/** 根据运行时世界状态处理本项目维护的订阅规则。 */
public interface WarframeWorldStateWatchService {

    /** 读取当前轮次可匹配的赏金条件，未获取快照时返回空列表。 */
    List<String> bountyFilters(WorldStateDTO current, WarframeSubscriptionTopic topic);

    /**
     * 匹配当前规则、认领事件并向具备发送连接的群组推送通知。
     *
     * @param current 最近成功发布的世界状态。
     */
    void notifyMatches(WorldStateDTO current);
}
