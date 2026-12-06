package com.nnm.bot.admin.schedule.notification;

import com.nnm.bot.admin.service.bot.notification.BotNotificationJobService;
import io.github.rdt.schedule.RdtScheduledTask;
import io.github.rdt.schedule.ScheduleDefinitionChangePolicy;
import io.github.rdt.schedule.ScheduleMisfirePolicy;
import io.github.rdt.schedule.ScheduleOptions;
import io.github.rdt.schedule.TaskDescriptor;
import io.github.rdt.spring.annotation.RdtScheduled;
import jakarta.annotation.Resource;

/** 定期派发到期预约通知并清理过期任务记录。 */
@RdtScheduled(id = "bot-notification-jobs", cron = "*/5 * * * * *", zone = "Asia/Shanghai")
public class NotificationJobTask implements RdtScheduledTask {
    /** 认领并派发已到计划时间的通知。 */
    @Resource
    private BotNotificationJobService botNotificationJobService;

    /** @return 到期通知扫描的展示信息和调度恢复策略 */
    @Override
    public TaskDescriptor descriptor() {
        return new TaskDescriptor() {
            /** @return RDT 管理端使用的任务名称 */
            @Override
            public String displayName() {
                return "通知到期投递与任务清理";
            }

            /** @return 合并错过的触发，由业务服务重新认领到期记录的策略 */
            @Override
            public ScheduleOptions options() {
                return ScheduleOptions.builder().maxAttempts(1).misfirePolicy(ScheduleMisfirePolicy.FIRE_ONCE)
                    .definitionChangePolicy(ScheduleDefinitionChangePolicy.UPDATE).build();
            }
        };
    }

    /** 派发已到期的预约通知，并由业务服务清理已过期的任务记录。 */
    @Override
    public void execute() {
        botNotificationJobService.dispatchDue();
    }
}
