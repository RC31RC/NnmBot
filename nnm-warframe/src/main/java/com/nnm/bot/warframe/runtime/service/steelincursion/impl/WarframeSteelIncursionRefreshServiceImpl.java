package com.nnm.bot.warframe.runtime.service.steelincursion.impl;

import com.nnm.bot.warframe.runtime.cache.steelincursion.WarframeSteelIncursionSnapshotStore;
import com.nnm.bot.warframe.runtime.client.steelincursion.WarframeSteelIncursionClient;
import com.nnm.bot.warframe.runtime.config.steelincursion.WarframeSteelIncursionProperties;
import com.nnm.bot.warframe.runtime.parser.steelincursion.WarframeSteelIncursionParser;
import com.nnm.bot.warframe.runtime.service.steelincursion.WarframeSteelIncursionRefreshService;
import jakarta.annotation.Resource;
import java.time.Clock;
import java.util.concurrent.locks.ReentrantLock;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import com.nnm.bot.warframe.runtime.pojo.dto.steelincursion.SteelIncursionEntryDTO;
import java.util.List;

/** 采集钢铁侵袭排期并维护当前实例的最近成功快照。 */
@Slf4j
@Service
public class WarframeSteelIncursionRefreshServiceImpl implements WarframeSteelIncursionRefreshService {
    private final ReentrantLock refreshLock = new ReentrantLock();

    @Resource
    private WarframeSteelIncursionClient warframeSteelIncursionClient;
    @Resource
    private WarframeSteelIncursionParser warframeSteelIncursionParser;
    @Resource
    private WarframeSteelIncursionSnapshotStore warframeSteelIncursionSnapshotStore;
    @Resource
    private WarframeSteelIncursionProperties warframeSteelIncursionProperties;
    @Resource
    private Clock warframeClock;

    /** 执行启动或例行调度发起的单次采集，失败后沿用原快照。 */
    @Override
    public void refresh() {
        if (!refreshLock.tryLock())
            return;
        try {
            try {
                List<SteelIncursionEntryDTO> entries =
                    warframeSteelIncursionParser.parse(warframeSteelIncursionClient.fetch());
                warframeSteelIncursionSnapshotStore.replace(entries, warframeClock.instant());
            } catch (RuntimeException exception) {
                log.warn("钢铁侵袭排期刷新失败，保留最近一次有效内存快照，等待下次检查 source={}", warframeSteelIncursionProperties.requestUrl(),
                    exception);
            }
        } finally {
            refreshLock.unlock();
        }
    }
}
