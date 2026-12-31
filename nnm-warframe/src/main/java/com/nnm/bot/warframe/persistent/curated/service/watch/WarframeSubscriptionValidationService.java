package com.nnm.bot.warframe.persistent.curated.service.watch;

import com.nnm.bot.warframe.persistent.curated.pojo.dto.watch.WarframeSubscriptionSpecDTO;
import com.nnm.bot.warframe.persistent.curated.constant.WarframeSubscriptionTopic;
import java.util.List;

/** 订阅预览与实际写入共用的资料校验。 */
public interface WarframeSubscriptionValidationService {
    /** 校验整条规则，未知条件或无法同时满足的字段拒绝创建，取消旧规则不调用。 */
    void validate(WarframeSubscriptionSpecDTO spec);

    /** 以校验采用的同一份地区目录提供跨轮次可选的任务名或挑战标题。 */
    List<String> bountyTitles(WarframeSubscriptionTopic topic);
}
