package com.nnm.bot.warframe.persistent.curated.event.watch;

import org.springframework.core.task.TaskExecutor;
import org.springframework.core.task.TaskRejectedException;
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

    /** 在发布线程只入队，交由单个消费者按快照顺序处理。 */
    @Resource
    private TaskExecutor watchEventExecutor;

    @Resource
    private WarframeWorldStateWatchService warframeWorldStateWatchService;

    /**
     * 处理当前实例发布的成功快照，不重新拉取上游数据。
     *
     * @param event 当前实例的世界状态更新事件。
     */
    @EventListener
    public void onWorldStateUpdated(WorldStateUpdatedEvent event) {
        if (event == null || event.current() == null)
            return;
        try {
            watchEventExecutor.execute(() -> {
                try {
                    warframeWorldStateWatchService.notifyMatches(event.current());
                } catch (RuntimeException failure) {
                    log.warn("世界状态已更新，本轮订阅检查失败 observedAt={}", event.observedAt(), failure);
                }
            });
        } catch (TaskRejectedException rejected) {
            // 尚未认领，下一次快照仍会匹配当时有效的事件。禁止回到刷新线程同步推送。
            log.warn("订阅检查队列已满或正在退出，本轮未认领 observedAt={}", event.observedAt(), rejected);
        }
    }
}
