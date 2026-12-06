package com.nnm.bot.warframe.runtime.service.arbitration.impl;

import com.nnm.bot.warframe.runtime.cache.arbitration.WarframeArbitrationSnapshotStore;
import com.nnm.bot.warframe.runtime.client.arbitration.WarframeArbitrationClient;
import com.nnm.bot.warframe.runtime.config.arbitration.WarframeArbitrationSourceProperties;
import com.nnm.bot.warframe.runtime.parser.arbitration.WarframeArbitrationScheduleParser;
import com.nnm.bot.warframe.runtime.service.arbitration.WarframeArbitrationRefreshService;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import java.time.Clock;
import java.time.Instant;
import java.util.concurrent.locks.ReentrantLock;
import com.nnm.bot.warframe.runtime.pojo.dto.arbitration.ArbitrationScheduleEntryDTO;
import java.util.List;

@Slf4j
@Service
public class WarframeArbitrationRefreshServiceImpl implements WarframeArbitrationRefreshService {
    private final ReentrantLock refreshLock = new ReentrantLock();

    @Resource
    private WarframeArbitrationClient warframeArbitrationClient;
    @Resource
    private WarframeArbitrationScheduleParser warframeArbitrationScheduleParser;
    @Resource
    private WarframeArbitrationSnapshotStore snapshots;
    @Resource
    private WarframeArbitrationSourceProperties warframeArbitrationSourceProperties;
    @Resource
    private Clock warframeClock;

    /** 仅在成功刷新间隔到期时请求上游；失败由定时任务下次检查时重试。 */
    @Override
    public void refresh() {
        refreshLock.lock();
        try {
            Instant now = warframeClock.instant();
            Instant lastFetchedAt = snapshots.current().fetchedAt();
            if (lastFetchedAt != null
                && now.isBefore(lastFetchedAt.plus(warframeArbitrationSourceProperties.getRefreshInterval()))) {
                return;
            }
            try {
                List<ArbitrationScheduleEntryDTO> entries =
                    warframeArbitrationScheduleParser.parse(warframeArbitrationClient.fetch());
                Instant completedAt = warframeClock.instant();
                snapshots.replace(entries, completedAt);
            } catch (RuntimeException exception) {
                log.warn("仲裁排期刷新失败，保留最近一次有效内存快照，等待下次检查 source={}", warframeArbitrationSourceProperties.requestUrl(),
                    exception);
            }
        } finally {
            refreshLock.unlock();
        }
    }
}
