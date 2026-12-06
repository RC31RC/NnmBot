package com.nnm.bot.admin.schedule.notification;

import com.nnm.bot.admin.service.system.notification.AdminNoticeService;
import io.github.rdt.schedule.RdtScheduledTask;
import io.github.rdt.schedule.TaskDescriptor;
import io.github.rdt.spring.annotation.RdtScheduled;
import jakarta.annotation.Resource;
import java.time.Instant;

/** 已过期的管理通知按小时清理，审核权限立即由预览自身的截止时间控制。 */
@RdtScheduled(id = "admin-notice-cleanup", cron = "0 0 * * * *", zone = "Asia/Shanghai")
public class AdminNoticeCleanupTask implements RdtScheduledTask {
    /** 根据后端时钟清理过期的后台通知。 */
    @Resource
    private AdminNoticeService adminNoticeService;

    /** @return 向 RDT 注册后台通知清理的展示信息 */
    @Override
    public TaskDescriptor descriptor() {
        return new TaskDescriptor() {
            /** @return RDT 管理端使用的名称 */
            @Override
            public String displayName() {
                return "管理通知到期清理";
            }
        };
    }

    /** 清理截止时间已到的后台通知。 */
    @Override
    public void execute() {
        adminNoticeService.cleanup(Instant.now());
    }
}
