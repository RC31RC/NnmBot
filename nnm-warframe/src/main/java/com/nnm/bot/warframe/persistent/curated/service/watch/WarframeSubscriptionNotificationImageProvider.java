package com.nnm.bot.warframe.persistent.curated.service.watch;

import com.nnm.bot.core.messaging.model.BotMessagePart.Image;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** 主动订阅通知的群主题图片边界。 */
public interface WarframeSubscriptionNotificationImageProvider {

    /**
     * @param groupId 被通知的逻辑群组标识
     * @param events 订阅命中的玩家可见字段，顺序与文字通知相同
     * @return 一张可附加到通知的图片，主题未配置时为空
     */
    Optional<Image> render(long groupId, List<Map<String, Object>> events);
}
