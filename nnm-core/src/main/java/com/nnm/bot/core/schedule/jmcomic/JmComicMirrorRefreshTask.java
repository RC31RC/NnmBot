package com.nnm.bot.core.schedule.jmcomic;

import com.nnm.bot.core.jmcomic.client.JmComicApiMirrors;
import jakarta.annotation.Resource;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** 定时刷新本实例的移动端镜像。 */
@Component
public class JmComicMirrorRefreshTask {
    /** 经匿名探活后发布本实例的候选地址。 */
    @Resource
    private JmComicApiMirrors jmComicApiMirrors;

    /** 启动后立即在刷新线程探测镜像和登录版本，随后按固定间隔刷新，JM 停用时 Service 跳过探活。 */
    @Scheduled(scheduler = "refreshScheduler", fixedDelayString = "15m")
    public void refreshJmComicApiMirrors() {
        jmComicApiMirrors.refresh();
    }
}
