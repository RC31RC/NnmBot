package com.nnm.bot.warframe.schedule.runtime.arbitration;

import com.nnm.bot.warframe.runtime.cache.arbitration.WarframeArbitrationRatingCache;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** 每个 JVM 仅同步共享汇总，启动和运行期间均不在命令或订阅线程访问 Redis。 */
@Component
@Slf4j
public class WarframeArbitrationRatingSyncTask {
    /** 本地只读评级视图。 */
    @Resource
    private WarframeArbitrationRatingCache warframeArbitrationRatingCache;

    /** Redis 暂不可用时保留上次快照，下一次本地调度自行恢复。 */
    @Scheduled(scheduler = "refreshScheduler", initialDelayString = "0s", fixedDelayString = "1m")
    public void sync() {
        try {
            warframeArbitrationRatingCache.reload();
        } catch (RuntimeException exception) {
            log.warn("同步仲裁评级失败，保留本地快照", exception);
        }
    }
}
