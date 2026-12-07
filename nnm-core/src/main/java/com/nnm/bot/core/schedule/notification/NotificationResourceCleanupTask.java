package com.nnm.bot.core.schedule.notification;

import com.nnm.bot.core.channel.notification.store.NotificationResourceStorage;
import io.github.rdt.schedule.RdtScheduledTask;
import io.github.rdt.schedule.TaskDescriptor;
import io.github.rdt.spring.annotation.RdtScheduled;
import jakarta.annotation.Resource;

/** 集群统一回收对象存储中的通知草稿及作业附件。 */
@RdtScheduled(id = "notification-resource-cleanup", cron = "0 10 * * * *", zone = "Asia/Shanghai")
public class NotificationResourceCleanupTask implements RdtScheduledTask {
    /** 提供附件的保留期限和删除规则。 */
    @Resource
    private NotificationResourceStorage notificationResourceStorage;

    /** @return 管理界面使用的通知附件清理任务定义 */
    @Override
    public TaskDescriptor descriptor() {
        return new TaskDescriptor() {
            /** @return 任务展示名称 */
            @Override
            public String displayName() {
                return "通知附件到期清理";
            }
        };
    }

    /** 清理两个通知附件前缀，失败由 RDT 记录。 */
    @Override
    public void execute() {
        notificationResourceStorage.deleteExpired();
    }
}
