package com.nnm.bot.core.schedule.jmcomic;

import com.nnm.bot.core.jmcomic.storage.JmComicArtifactCache;
import io.github.rdt.schedule.RdtScheduledTask;
import io.github.rdt.schedule.TaskDescriptor;
import io.github.rdt.spring.annotation.RdtScheduled;
import jakarta.annotation.Resource;
import java.time.Instant;

/** 集群每小时回收超过保留期的 JM 文件。 */
@RdtScheduled(id = "jmcomic-artifact-cleanup", cron = "0 15 * * * *", zone = "Z")
public class JmComicArtifactCleanupTask implements RdtScheduledTask {
    /** 管理已生成文件的保留期限。 */
    @Resource
    private JmComicArtifactCache jmComicArtifactCache;

    /** @return JM 成品清理在 RDT 中的展示定义 */
    @Override
    public TaskDescriptor descriptor() {
        return new TaskDescriptor() {
            /** @return RDT 管理端使用的任务名称 */
            @Override
            public String displayName() {
                return "JM 成品清理";
            }
        };
    }

    /** 释放超过保留期限的 JM 成品。 */
    @Override
    public void execute() {
        jmComicArtifactCache.cleanup(Instant.now());
    }
}
