package com.nnm.bot.warframe.schedule.persistent.curated.forum;

import com.nnm.bot.warframe.persistent.curated.service.forum.ForumFileService;
import io.github.rdt.schedule.RdtScheduledTask;
import io.github.rdt.schedule.TaskDescriptor;
import io.github.rdt.spring.annotation.RdtScheduled;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;

/** 集群统一回收对象存储中的过期论坛临时文件。 */
@Slf4j
@RdtScheduled(id = "forum-temporary-file-cleanup", cron = "0 40 */2 * * *", zone = "Asia/Shanghai")
public class ForumTemporaryFileCleanupTask implements RdtScheduledTask {
    /** 按论坛临时文件的保留期限删除对象。 */
    @Resource
    private ForumFileService forumFileService;

    /** @return 管理界面使用的论坛临时文件清理任务定义 */
    @Override
    public TaskDescriptor descriptor() {
        return new TaskDescriptor() {
            /** @return 任务展示名称 */
            @Override
            public String displayName() {
                return "论坛临时文件到期清理";
            }
        };
    }

    /** 执行一轮过期对象清理。 */
    @Override
    public void execute() {
        int deleted = forumFileService.cleanExpiredTemporaryFiles();
        if (deleted > 0) {
            log.info("已清理过期论坛临时文件 {} 个", deleted);
        }
    }
}
