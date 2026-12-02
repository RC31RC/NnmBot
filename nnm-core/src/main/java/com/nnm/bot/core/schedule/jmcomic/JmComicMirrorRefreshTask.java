package com.nnm.bot.core.schedule.jmcomic;

import com.nnm.bot.core.jmcomic.client.JmComicApiMirrors;
import com.nnm.bot.core.jmcomic.config.JmComicProperties;
import jakarta.annotation.Resource;
import java.time.Duration;
import org.springframework.scheduling.annotation.SchedulingConfigurer;
import org.springframework.scheduling.config.FixedDelayTask;
import org.springframework.scheduling.config.ScheduledTaskRegistrar;
import org.springframework.stereotype.Component;

/** 周期刷新本实例的移动端镜像，首轮在应用就绪后的调度线程执行。 */
@Component
public class JmComicMirrorRefreshTask implements SchedulingConfigurer {
    /** 经匿名探活后发布本实例的候选地址。 */
    @Resource
    private JmComicApiMirrors mirrors;
    /** 刷新周期与 JM 总开关。 */
    @Resource
    private JmComicProperties properties;

    @Override
    public void configureTasks(ScheduledTaskRegistrar tasks) {
        if (properties.isEnabled()) {
            tasks.addFixedDelayTask(
                new FixedDelayTask(mirrors::refresh, properties.getMirrorRefreshInterval(), Duration.ofSeconds(15)));
        }
    }
}
