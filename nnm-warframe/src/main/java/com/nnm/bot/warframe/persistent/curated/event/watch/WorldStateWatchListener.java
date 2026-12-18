package com.nnm.bot.warframe.persistent.curated.event.watch;

import com.nnm.bot.warframe.persistent.curated.service.watch.WarframeWorldStateWatchService;
import com.nnm.bot.warframe.runtime.event.worldstate.WorldStateUpdatedEvent;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/** 将本实例世界状态更新事件转交给订阅业务服务。 */
@Slf4j
@Component
public class WorldStateWatchListener {

    @Resource
    private WarframeWorldStateWatchService warframeWorldStateWatchService;

    /**
     * 处理当前实例发布的成功快照，不重新拉取上游数据。
     *
     * @param event 当前实例的世界状态更新事件。
     */
    @EventListener
    public void onWorldStateUpdated(WorldStateUpdatedEvent event) {
        if (event != null && event.current() != null) {
            try {
                warframeWorldStateWatchService.notifyMatches(event.current());
            } catch (RuntimeException failure) {
                // 快照此时已经生效，通知依赖的故障不影响本次世界数据刷新。
                log.warn("世界状态已更新，本轮订阅检查失败 observedAt={}", event.observedAt(), failure);
            }
        }
    }
}
