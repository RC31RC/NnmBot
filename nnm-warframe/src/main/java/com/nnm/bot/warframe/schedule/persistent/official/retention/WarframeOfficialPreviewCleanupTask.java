package com.nnm.bot.warframe.schedule.persistent.official.retention;

import com.nnm.bot.warframe.persistent.official.service.dataset.WarframeOfficialRetentionService;
import com.nnm.bot.warframe.persistent.official.service.dataset.WarframeOfficialApprovalRecoveryService;
import com.nnm.bot.warframe.persistent.official.constant.OfficialDataConstants.ImportStatus;
import com.nnm.bot.warframe.persistent.official.config.WarframeOfficialImportProperties;
import com.nnm.bot.warframe.persistent.official.repository.snapshot.WarframeOfficialImportBatchRepository;
import com.nnm.bot.warframe.persistent.official.repository.snapshot.WarframeOfficialRefreshStagingRepository;
import com.nnm.bot.warframe.persistent.official.pojo.entity.snapshot.WarframeOfficialRefreshStaging;
import java.time.Instant;
import lombok.extern.slf4j.Slf4j;
import io.github.rdt.schedule.RdtScheduledTask;
import io.github.rdt.schedule.ScheduleDefinitionChangePolicy;
import io.github.rdt.schedule.ScheduleMisfirePolicy;
import io.github.rdt.schedule.ScheduleOptions;
import io.github.rdt.schedule.TaskDescriptor;
import io.github.rdt.schedule.TaskFailureException;
import io.github.rdt.spring.annotation.RdtScheduled;
import jakarta.annotation.Resource;

/** 集群级回收已过期的官方预览及不再引用的快照对象。 */
@RdtScheduled(id = "warframe-official-preview-cleanup", cron = "0 */5 * * * *", zone = "Asia/Shanghai")
@Slf4j
public class WarframeOfficialPreviewCleanupTask implements RdtScheduledTask {
    @Resource
    private WarframeOfficialRetentionService retention;
    @Resource
    private WarframeOfficialApprovalRecoveryService recovery;
    @Resource
    private WarframeOfficialImportBatchRepository batches;
    @Resource
    private WarframeOfficialRefreshStagingRepository staging;
    @Resource
    private WarframeOfficialImportProperties warframeOfficialImportProperties;

    /**
     * 声明官方预览对象的集群级回收周期。
     *
     * @return RDT 调度任务描述。
     */
    @Override
    public TaskDescriptor descriptor() {
        return new TaskDescriptor() {
            /**
             * 返回集群调度列表中的任务名称。
             *
             * @return 面向管理端和调度日志的任务名称。
             */
            @Override
            public String displayName() {
                return "官方数据预览与快照清理";
            }

            /**
             * 返回集群级预览清理周期。
             *
             * @return 使用官方预览清理时区的 Cron 计划。
             */

            /**
             * 配置错过执行和调度定义变更时的处理策略。
             *
             * @return 单次补偿执行且允许更新定义的调度选项。
             */
            @Override
            public ScheduleOptions options() {
                return ScheduleOptions.builder().maxAttempts(1).misfirePolicy(ScheduleMisfirePolicy.FIRE_ONCE)
                    .definitionChangePolicy(ScheduleDefinitionChangePolicy.UPDATE).build();
            }
        };
    }

    /**
     * 清理过期对象并逐项尝试回收遗留的上传账本。
     *
     * @throws TaskFailureException 本轮有遗留上传账本回收失败
     */
    @Override
    public void execute() {
        int failed = 0;
        Instant cutoff = Instant.now().minus(warframeOfficialImportProperties.getStaleStagingTtl());
        for (WarframeOfficialRefreshStaging work : staging.findAllByCreatedAtBefore(cutoff)) {
            try {
                recovery.recoverStaging(work.getId());
            } catch (RuntimeException exception) {
                failed++;
                log.warn("官方上传账本 {} 清理待重试", work.getId(), exception);
            }
        }
        retention.cleanupExpired();
        if (failed > 0)
            throw TaskFailureException.permanent("有 %d 项官方上传账本待清理".formatted(failed));
    }
}
