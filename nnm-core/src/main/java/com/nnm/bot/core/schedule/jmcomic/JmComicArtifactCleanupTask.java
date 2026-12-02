package com.nnm.bot.core.schedule.jmcomic;

import com.nnm.bot.core.jmcomic.storage.JmComicArtifactCache;
import io.github.rdt.schedule.RdtScheduledTask;
import io.github.rdt.schedule.ScheduleOptions;
import io.github.rdt.schedule.ScheduleSpec;
import io.github.rdt.schedule.TaskDescriptor;
import io.github.rdt.spring.annotation.RdtScheduled;
import jakarta.annotation.Resource;
import java.time.Instant;
import java.time.ZoneOffset;

/** 集群每小时回收超过保留期的 JM 文件。 */
@RdtScheduled(id = "jmcomic-artifact-cleanup")
public class JmComicArtifactCleanupTask implements RdtScheduledTask {
    @Resource
    private JmComicArtifactCache artifacts;

    @Override
    public TaskDescriptor descriptor() {
        return new TaskDescriptor() {
            @Override
            public String displayName() {
                return "JM 成品清理";
            }

            @Override
            public ScheduleSpec schedule() {
                return new ScheduleSpec.Cron("0 15 * * * *", ZoneOffset.UTC);
            }

            @Override
            public ScheduleOptions options() {
                return ScheduleOptions.builder().build();
            }
        };
    }

    @Override
    public void execute() {
        artifacts.cleanup(Instant.now());
    }
}
