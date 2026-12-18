package com.nnm.bot.warframe.schedule.persistent.official.apply;

import static com.nnm.bot.warframe.persistent.official.constant.OfficialDataConstants.APPLY_POLL_SECONDS;

import com.nnm.bot.warframe.persistent.official.service.dataset.WarframeOfficialApplyWorkService;
import jakarta.annotation.Resource;
import java.util.concurrent.TimeUnit;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** 每个实例本地轮询一个文件；不使用集群独占调度，跨节点由数据库认领。 */
@Slf4j
@Component
public class WarframeOfficialApplyPollTask {
    @Resource
    private WarframeOfficialApplyWorkService warframeOfficialApplyWorkService;

    /** 轮询并处理当前实例可认领的官方数据审批工作项。 */
    @Scheduled(scheduler = "officialApplyScheduler", initialDelay = APPLY_POLL_SECONDS, fixedDelay = APPLY_POLL_SECONDS,
        timeUnit = TimeUnit.SECONDS)
    public void processOfficialApprovalWork() {
        try {
            warframeOfficialApplyWorkService.processAvailable();
        } catch (RuntimeException exception) {
            log.warn("官方审批工作项轮询将在下次调度重试", exception);
        }
    }
}
